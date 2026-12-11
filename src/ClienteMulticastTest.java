import java.io.FileInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.InetAddress;
import java.net.MulticastSocket;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

public class ClienteMulticastTest {

    @SuppressWarnings("deprecation")
    public static void main(String[] args) {
        try {
            Properties props = new Properties();
            try (FileInputStream fis = new FileInputStream("config/red.properties")) {
                props.load(fis);
            }

            String ipGrupo = props.getProperty("multicast.ip", "228.5.6.7");
            int puerto = Integer.parseInt(props.getProperty("multicast.puerto", "9877"));
            InetAddress grupo = InetAddress.getByName(ipGrupo);
            //Alta en el grupo multicast
            try (MulticastSocket msocket = new MulticastSocket(puerto)) {
                msocket.joinGroup(grupo);
                System.out.println("[CLIENTE MULTICAST] Unido al grupo " + ipGrupo + ":" + puerto);
                System.out.println("Esperando avisos (recibirá hasta 5 mensajes antes de salir)...");

                byte[] buffer = new byte[1024];
                DatagramPacket paquete = new DatagramPacket(buffer, buffer.length);

                for (int i = 0; i < 5; i++) {
                    msocket.receive(paquete); // bloquea hasta que llega un datagrama
                    String mensaje = new String(
                            paquete.getData(),
                            paquete.getOffset(),
                            paquete.getLength(),
                            StandardCharsets.UTF_8
                    );
                    System.out.println("[AVISO RECIBIDO] " + mensaje);
                    //Restablece el tamaño antes de reutilizar el paquete
                    paquete.setLength(buffer.length);
                }
                //baja ordenada del grupo
                msocket.leaveGroup(grupo);
                System.out.println("[CLIENTE MULTICAST] Salida ordenada del grupo.");
            }
        } catch (IOException e) {
            System.err.println("Error en ClienteMulticastTest: " + e.getMessage());
        }
    }
}