import java.io.FileInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Properties;
import java.util.Scanner;
import java.net.MulticastSocket;


public class EmisorMulticast implements Runnable {
    //destino de la difusión y estado del emisor
    private final InetAddress grupo;
    private final int puerto;
    private final DatabaseManager db;
    private volatile boolean ejecutando = true;

    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    //lee la direccion y el puerto del grupo desde la configuración
    public EmisorMulticast(String rutaConfig, DatabaseManager db) throws IOException {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(rutaConfig)) {
            props.load(fis);
        }
        String ipGrupo = props.getProperty("multicast.ip", "228.5.6.7");
        this.puerto = Integer.parseInt(props.getProperty("multicast.puerto", "9877"));
        this.grupo = InetAddress.getByName(ipGrupo);
        this.db = db;
    }

    /*
     Envía un datagrama multicast a todos los clientes suscritos al grupo.
     Método sincronizado para que varios hilos para que por ejemplo ServidorTCP puedan invocarlo sin colisiones.
     */
    public synchronized void difundir(String tipo, String titulo, String detalle) {
        String timestamp = LocalDateTime.now().format(FORMATO_HORA);
        String trama = String.join("|", "MULTICAST", timestamp, tipo, titulo, detalle);
        byte[] buffer = trama.getBytes(StandardCharsets.UTF_8);

        try (MulticastSocket socket = new MulticastSocket()) {
            socket.setTimeToLive(2);
            DatagramPacket paquete = new DatagramPacket(buffer, buffer.length, grupo, puerto);
             socket.send(paquete);
            System.out.println("[MULTICAST] Difusión enviada a " + grupo.getHostAddress() + ":" + puerto + " -> " + trama);
        }
        
        catch (IOException e) {
            System.err.println("[MULTICAST] Error al enviar datagrama: " + e.getMessage());
        }
    }

     // Hilo en segundo plano para enviar recordatorios periódicos de eventos activos

    @Override
    public void run() {
        System.out.println("[MULTICAST] Emisor listo en grupo " + grupo.getHostAddress() + ":" + puerto);
        while (ejecutando) {
            try {
                Thread.sleep(60_000); // Recordatorio cada 60 segundos si hay conexión con BD
                if (db != null) {
                    String resumen = db.obtenerResumenRapido();
                    String[] partes = resumen.split("\\|");
                    if (partes.length == 2) {
                        difundir("RECORDATORIO", "Resumen Comunidad",
<<<<<<< HEAD
                                "Avisos activos: " + partes[0] + " | Eventos activos: " + partes[1]);
=======
                                "Avisos activos: " + partes + " | Eventos activos: " + partes[0]);
>>>>>>> 1d212e1d834ace89857f2f62691114f3063ad263
                    }
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.err.println("[MULTICAST] Error en ciclo periódico: " + e.getMessage());
            }
        }
    }
    
    public void detener() {
        this.ejecutando = false;
    }

    // Main temporal para probar el emisor multicast de forma aislada
    public static void main(String[] args) {
        try {
            EmisorMulticast emisor = new EmisorMulticast("config/red.properties", null);
            System.out.println("=== PRUEBA EMISOR MULTICAST ===");
            System.out.println("Escribe un aviso para difundirlo a todos los clientes (o 'SALIR' para terminar):");

            try (Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8)) {
                while (true) {
                    System.out.print("Aviso > ");
                    String texto = scanner.nextLine().trim();
                    if ("SALIR".equalsIgnoreCase(texto)) {
                        break;
                    }
                    if (!texto.isEmpty()) {
                        emisor.difundir("AVISO", "Anuncio General", texto);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Error iniciando EmisorMulticast: " + e.getMessage());
        }
    }
}
