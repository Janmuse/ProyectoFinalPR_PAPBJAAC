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
import java.net.NetworkInterface;


public class EmisorMulticast implements Runnable {

    private final InetAddress grupo;
    private final int puerto;
    private final DatabaseManager db;
    private volatile boolean ejecutando = true;
    private final String host;
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public EmisorMulticast(String rutaConfig, DatabaseManager db) throws IOException {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(rutaConfig)) {
            props.load(fis);
        }
        String ipGrupo = props.getProperty("multicast.ip", "228.5.6.7");
        this.puerto = Integer.parseInt(props.getProperty("multicast.puerto", "9877"));
        this.grupo = InetAddress.getByName(ipGrupo);
        this.db = db;
        this.host = props.getProperty("server.host");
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
            
            NetworkInterface nif = NetworkInterface.getByInetAddress(InetAddress.getByName(host));
            if (nif != null) {
                socket.setNetworkInterface(nif);
            }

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
                                "Avisos activos: " + partes[0] + " | Eventos activos: " + partes[1]);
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
