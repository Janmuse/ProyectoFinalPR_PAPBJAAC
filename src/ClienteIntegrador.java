import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Scanner;
import java.util.Set;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/*
    Incluye dos tipos de clientes
    Soporta dos tipos de nodos mediante argumento de arranque:
    "admin": gestión financiera (SSL), usuarios (SSL), eventos (TCP) y diagnóstico (UDP).
    "comunidad": consulta de eventos/asistencias (TCP), escucha de avisos (Multicast) y telemetría/heartbeat (UDP).
 */
public class ClienteIntegrador {

    private static final int TIMEOUT_SOCKET_MS = 120_000; // 2 min de espera en lectura TCP/SSL
    private static final int TIMEOUT_UDP_MS = 2_000;      // 2 seg por intento UDP
    private static final int REINTENTOS_UDP = 3;          // Tolerancia ante pérdida de datagramas
    private static final int SEGUNDOS_HEARTBEAT = 15;     // Latido periódico de conexión activa

    private final Properties props = new Properties();
    private final Scanner teclado = new Scanner(System.in, StandardCharsets.UTF_8);
    private volatile boolean activo = true;

    // Canales persistentes orientados a conexión 
    private SSLSocket sslSocket;
    private BufferedReader sslIn;
    private PrintWriter sslOut;

    private Socket tcpSocket;
    private BufferedReader tcpIn;
    private PrintWriter tcpOut;

    // Canal grupal sin conexión para recibir avisos globales en tiempo real
    private MulticastSocket mcSocket;
    private InetAddress grupo;

    private String token;
    private String rol;
    private final String modo;

    private ClienteIntegrador(String modo) {
        this.modo = modo;
    }

    public static void main(String[] args) {
        // Args[0] indica el modo de operación: "admin" o "comunidad"
        if (args.length != 1 || !Set.of("admin", "comunidad").contains(args[0])) {
            System.out.println("Uso: java ClienteIntegrador <admin|comunidad>");
            return;
        }

        ClienteIntegrador cliente = new ClienteIntegrador(args[0]);
        try {
            cliente.cargarConfig("config/red.properties");

            // 1. Primero abrimos canal cifrado SSL/TLS para autenticar credenciales
            cliente.conectarSSL();
            if (!cliente.login()) {
                System.out.println("Demasiados intentos fallidos.");
                return;
            }

            // 2. Con el token validado, abrimos la sesión TCP confiable para eventos y asistencias
            cliente.conectarTCP();

            // 3. Si el nodo es de tipo comunidad, activamos escucha grupal Multicast y heartbeat UDP
            if (cliente.esComunidad()) {
                cliente.unirseAlGrupo();
                cliente.iniciarHeartbeat();
            }
            //4. Mostramos información de sesión y lanzamos el menú interactivo
            System.out.println("Sesión iniciada | Rol: " + cliente.rol + " | Modo: " + cliente.modo);
            cliente.menu();

        } catch (SSLException e) {
            System.err.println("Error de certificado o cifrado TLS: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Error de red: " + e.getMessage());
        } finally {
            cliente.cerrar();
        }
    }

    // CONFIGURACIÓN Y CONEXIONES 

    private void cargarConfig(String ruta) throws IOException {
        try (FileInputStream fis = new FileInputStream(ruta)) {
            props.load(fis);
        }
    }

    private String host() {
        return props.getProperty("server.host");
    }

    private int puerto(String clave) {
        return Integer.parseInt(props.getProperty(clave));
    }

    // Establece el socket seguro usando el TrustStore configurado para validar el certificado del servidor
    private void conectarSSL() throws IOException {
        System.setProperty("javax.net.ssl.trustStore", props.getProperty("ssl.truststore"));
        System.setProperty("javax.net.ssl.trustStorePassword", props.getProperty("ssl.truststore.password"));

        SSLSocketFactory fabrica = (SSLSocketFactory) SSLSocketFactory.getDefault();
        sslSocket = (SSLSocket) fabrica.createSocket(host(), puerto("puerto.ssl"));
        sslSocket.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
        sslSocket.setSoTimeout(TIMEOUT_SOCKET_MS);
        sslSocket.startHandshake(); // Fuerza negociación TLS antes de enviar datos

        sslIn = lector(sslSocket);
        sslOut = escritor(sslSocket);
    }

    // Establece conexión TCP estándar orientada a flujo con codificación UTF-8 explícita
    private void conectarTCP() throws IOException {
        tcpSocket = new Socket(host(), puerto("puerto.tcp"));
        tcpSocket.setSoTimeout(TIMEOUT_SOCKET_MS);
        tcpIn = lector(tcpSocket);
        tcpOut = escritor(tcpSocket);
    }

    private static BufferedReader lector(Socket s) throws IOException {
        return new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
    }

    private static PrintWriter escritor(Socket s) throws IOException {
        return new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    //ENVÍO POR PROTOCOLO

    private String enviar(BufferedReader in, PrintWriter out, String comando) throws IOException {
        out.println(comando);
        String linea = in.readLine();
        if (linea == null) {
            throw new IOException("El servidor cerró la conexión inesperadamente.");
        }
        return linea;
    }

    // Canal SSL: usado para login, movimientos financieros y gestión de usuarios/roles
    private String enviarSSL(String comando) throws IOException {
        return enviar(sslIn, sslOut, comando);
    }

    // Canal TCP: eventos/asistencias
    private String enviarTCP(String comando) throws IOException {
        return enviar(tcpIn, tcpOut, comando);
    }

    // Canal UDP Unicast: sin conexión; usa datagramas rápidos con timeout y reintentos ante pérdida
    private String enviarUDP(String mensaje) throws IOException {
        byte[] datos = mensaje.getBytes(StandardCharsets.UTF_8);
        InetAddress destino = InetAddress.getByName(host());
        int puerto = puerto("puerto.udp");

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(TIMEOUT_UDP_MS);
            byte[] buffer = new byte[1024];
            DatagramPacket entrada = new DatagramPacket(buffer, buffer.length);
            //El ciclo se detiene cuando hay exito gracias al return dentro del try-catch
            for (int intento = 1; intento <= REINTENTOS_UDP; intento++) {
                socket.send(new DatagramPacket(datos, datos.length, destino, puerto));
                try {
                    entrada.setLength(buffer.length); // Restablece longitud 
                    socket.receive(entrada);
                    return new String(entrada.getData(), entrada.getOffset(), entrada.getLength(), StandardCharsets.UTF_8);
                } catch (SocketTimeoutException e) {
                    // Si el datagrama se pierde o tarda más de 2s, se reintenta
                }
            }
        }
        throw new SocketTimeoutException("Sin respuesta UDP tras " + REINTENTOS_UDP + " intentos.");
    }

    //AUTENTICACIÓN SSL

    private boolean login() throws IOException {
        for (int intento = 1; intento <= 3; intento++) {
            String usuario = leer("Usuario");
            String password = leer("Password");

            String respuesta = enviarSSL("LOGIN|" + usuario + "|" + password);
            String[] partes = respuesta.split("\\|");
            if (partes[0].equals("OK") && partes.length >= 5) {
                rol = partes[3];
                token = partes[4];
                return true;
            }
            System.out.println("Acceso denegado: " + respuesta);
        }
        return false;
    }

    //MULTICAST Y HEARTBEAT UDP

    // Une al cliente al grupo 228.5.6.7 y lanza un hilo secundario "hilo-multicast" para no bloquear el menú
    @SuppressWarnings("deprecation")
    private void unirseAlGrupo() throws IOException {
        grupo = InetAddress.getByName(props.getProperty("multicast.ip"));
        int puerto = puerto("multicast.puerto");
        mcSocket = new MulticastSocket(puerto);

        NetworkInterface nif = NetworkInterface.getByInetAddress(InetAddress.getByName(host()));
        mcSocket.joinGroup(new InetSocketAddress(grupo, puerto), nif);

        Thread hilo = new Thread(this::escucharAvisos, "hilo-multicast");
        hilo.setDaemon(true);
        hilo.start();
    }

    // Hilo oyente desacoplado: recibe avisos globales 1-a-muchos en segundo plano
    private void escucharAvisos() {
        byte[] buffer = new byte[2048];
        DatagramPacket paquete = new DatagramPacket(buffer, buffer.length);
        while (activo) {
            try {
                paquete.setLength(buffer.length);
                mcSocket.receive(paquete);
                String texto = new String(paquete.getData(), paquete.getOffset(), paquete.getLength(), StandardCharsets.UTF_8);
                String[] p = texto.split("\\|", 5);
                if (p.length == 5) {
                    System.out.printf("%n>>> [AVISO %s] %s: %s <<<%n> ", p[2], p[3], p[4]);
                } else {
                    System.out.printf("%n>>> [AVISO] %s <<<%n> ", texto);
                }
            } catch (IOException e) {
                if (activo) {
                    System.err.println("[Multicast] Error al recibir: " + e.getMessage());
                }
                break;
            }
        }
    }

    // Hilo secundario que envía PING por UDP cada 15s para verificar disponibilidad sin saturar TCP
    private void iniciarHeartbeat() {
        Thread hilo = new Thread(() -> {
            while (activo) {
                try {
                    Thread.sleep(SEGUNDOS_HEARTBEAT * 1000L);
                    enviarUDP("PING|" + token);
                } catch (InterruptedException e) {
                    return;
                } catch (IOException e) {
                    System.err.println("[Heartbeat UDP] " + e.getMessage());
                }
            }
        }, "hilo-heartbeat");
        hilo.setDaemon(true);
        hilo.start();
    }

    //MENÚ INTERACTIVO 

    private boolean esComunidad() {
        return modo.equals("comunidad");
    }

    private boolean tieneRol(String... roles) {
        return Set.of(roles).contains(rol);
    }

    private void menu() {
        while (true) {
            mostrarOpciones();
            String opcion = teclado.nextLine().trim();
            if (opcion.equals("0")) {
                return;
            }
            try {
                ejecutar(opcion);
            } catch (SocketTimeoutException e) {
                System.out.println("Timeout: el servidor no respondió a tiempo.");
            } catch (SSLException e) {
                System.out.println("Error de seguridad TLS: " + e.getMessage());
            } catch (IOException e) {
                System.out.println("Conexión perdida: " + e.getMessage());
                return;
            }
        }
    }

    private void mostrarOpciones() {
        System.out.println("\n -- [ MENÚ " + rol + " | modo " + modo + "] -- ");
        System.out.println("1. [TCP] Listar eventos y avisos");
        if (esComunidad()) {
            System.out.println("2. [TCP] Registrar asistencia a evento");
            System.out.println("3. [UDP] Consultar estado del servidor");
        } else {
            if (tieneRol("SECRETARIO", "ADMIN", "SUPERUSUARIO")) System.out.println("4. [TCP] Crear aviso o evento");
            if (tieneRol("TESORERO", "SUPERUSUARIO")) System.out.println("5. [SSL] Registrar movimiento financiero");
            if (tieneRol("TESORERO", "ADMIN", "SUPERUSUARIO")) System.out.println("6. [SSL] Cons ultar balance financiero");
            if (tieneRol("ADMIN", "SUPERUSUARIO")) System.out.println("7. [SSL] Crear usuario");
            if (tieneRol("SUPERUSUARIO")) System.out.println("8. [SSL] Cambiar rol de usuario");
            System.out.println("9. [UDP] Diagnóstico rápido (ESTADO y ECHO)");
        }
        System.out.println("0. Cerrar sesión y salir");
        System.out.print("> ");
    }

    private void ejecutar(String opcion) throws IOException {
        if (!opcionDisponible(opcion)) {
            System.out.println("Opción no disponible en modo " + modo);
            return;
        }
        switch (opcion) {
            case "1" -> mostrarEventos(enviarTCP("LISTAR_EVENTOS|" + token));
            case "2" -> registrarAsistencia();
            case "3" -> System.out.println(enviarUDP("ESTADO|" + token));
            case "4" -> crearAviso();
            case "5" -> registrarMovimiento();
            case "6" -> System.out.println(enviarSSL("CONSULTAR_BALANCE|" + token));
            case "7" -> crearUsuario();
            case "8" -> cambiarRol();
            case "9" -> diagnosticoUDP();
            default  -> System.out.println("Opción no válida.");
        }
    }

    private boolean opcionDisponible(String opcion) {
        if (esComunidad()) {
            return Set.of("0", "1", "2", "3").contains(opcion);
        }
        return !Set.of("2", "3").contains(opcion);
    }

    private void registrarAsistencia() throws IOException {
        String id = leer("ID del evento");
        String estado = leer("Estado (CONFIRMADA/ASISTIO/CANCELADA)");
        System.out.println(enviarTCP("REGISTRAR_ASISTENCIA|" + token + "|" + id + "|" + estado));
    }

    private void crearAviso() throws IOException {
        String tipo = leer("Tipo (AVISO/EVENTO)");
        String titulo = leer("Título");
        String descripcion = leer("Descripción");
        String fecha = leer("Fecha (yyyy-MM-dd HH:mm o N/A)");
        System.out.println(enviarTCP("CREAR_EVENTO|" + token + "|" + tipo + "|" + titulo + "|" + descripcion + "|" + fecha));
    }

    private void registrarMovimiento() throws IOException {
        String miembro = leer("ID del miembro");
        String tipo = leer("Tipo (APORTACION/EGRESO)");
        String monto = leer("Monto");
        String concepto = leer("Concepto");
        System.out.println(enviarSSL("REGISTRAR_MOVIMIENTO|" + token + "|" + miembro + "|" + tipo + "|" + monto + "|" + concepto));
    }

    private void crearUsuario() throws IOException {
        String usuario = leer("Usuario nuevo");
        String password = leer("Password");
        String nombre = leer("Nombre completo");
        String rolNuevo = leer("Rol (INTEGRANTE/TESORERO/SECRETARIO/ADMIN/SUPERUSUARIO)");
        System.out.println(enviarSSL("CREAR_USUARIO|" + token + "|" + usuario + "|" + password + "|" + nombre + "|" + rolNuevo));
    }

    private void cambiarRol() throws IOException {
        String id = leer("ID del usuario");
        String rolNuevo = leer("Nuevo rol");
        System.out.println(enviarSSL("CAMBIAR_ROL|" + token + "|" + id + "|" + rolNuevo));
    }

    private void diagnosticoUDP() throws IOException {
        System.out.println("Estado -> " + enviarUDP("ESTADO|" + token));
        String texto = leer("Mensaje para prueba ECHO");
        System.out.println("Echo   -> " + enviarUDP("ECHO|" + token + "|" + texto));
    }

    // Valida que no se ingrese '|' porque es el delimitador de tramas del protocolo
    private String leer(String etiqueta) {
        while (true) {
            System.out.print(etiqueta + ": ");
            String texto = teclado.nextLine().trim();
            if (!texto.contains("|")) {
                return texto;
            }
            System.out.println("Error: no uses el carácter '|' (reservado para el protocolo).");
        }
    }

    private void mostrarEventos(String respuesta) {
        if (respuesta.equals("OK|EVENTOS|VACIO")) {
            System.out.println("No hay eventos activos.");
            return;
        }
        String[] p = respuesta.split("\\|", 3);
        if (p.length < 3 || !p[0].equals("OK")) {
            System.out.println(respuesta);
            return;
        }
        for (String evento : p[2].split("#")) {
            String[] c = evento.split(";");
            if (c.length == 4) {
                System.out.printf("#%s [%s] %s (%s)%n", c[0], c[1], c[2], c[3]);
            }
        }
    }

    //CIERRE DE RECURSOS

    private void cerrar() {
        activo = false;
        despedirse();
        salirDelGrupo();
        cerrarRecurso(tcpSocket);
        cerrarRecurso(sslSocket);
    }

    private void despedirse() {
        try {
            if (sslOut != null && token != null) enviarSSL("LOGOUT|" + token);
        } catch (IOException ignored) {}
        try {
            if (tcpOut != null) enviarTCP("SALIR");
        } catch (IOException ignored) {}
    }
    @SuppressWarnings("deprecation")
    private void salirDelGrupo() {
        if (mcSocket == null) return;
        try {
            mcSocket.leaveGroup(grupo);
        } catch (IOException e) {
            System.err.println("No se pudo salir del grupo Multicast: " + e.getMessage());
        }
        mcSocket.close();
    }

    private void cerrarRecurso(Closeable recurso) {
        if (recurso == null) return;
        try {
            recurso.close();
        } catch (IOException ignored) {}
    }
}
