import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class ClientePruebaUDP {

    public static void main(String[] args) {
        String host = "127.0.0.1";
        int puerto = 7777;

        try (DatagramSocket socket = new DatagramSocket();
             Scanner sc = new Scanner(System.in, StandardCharsets.UTF_8)) {

            socket.setSoTimeout(3000); 
            InetAddress direccion = InetAddress.getByName(host);
            //Estado muestra que el cliente UDP está listo para enviar y recibir mensajes
            //Ping manda un mensaje de prueba al servidor UDP y espera una respuesta
            System.out.println("Cliente UDP Unicast listo (destino " + host + ":" + puerto + ")");
            System.out.println("Ejemplos: PING|tu_token  |  ESTADO|tu_token  |  SALIR");

            while (true) {
                System.out.print("> ");
                String cmd = sc.nextLine().trim();
                if ("SALIR".equalsIgnoreCase(cmd)) break;
                if (cmd.isEmpty()) continue;

                byte[] salida = cmd.getBytes(StandardCharsets.UTF_8);
                DatagramPacket envio = new DatagramPacket(salida, salida.length, direccion, puerto);
                socket.send(envio);

                byte[] buffer = new byte[1024];
                DatagramPacket entrada = new DatagramPacket(buffer, buffer.length);
                try {
                    socket.receive(entrada);
                    String respuesta = new String(
                        entrada.getData(),
                        entrada.getOffset(),
                        entrada.getLength(),
                        StandardCharsets.UTF_8
                    );
                    System.out.println("Servidor UDP: " + respuesta);
                } catch (SocketTimeoutException e) {
                    System.out.println("Timeout: sin respuesta del servidor UDP.");
                }
            }
        } catch (IOException e) {
            System.err.println("Error UDP: " + e.getMessage());
        }
    }
}