import java.io.*;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Scanner;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public class ClienteSSLTest {
    //Se conecta al servidor y envía los comandos que escribe el usuario
    public static void main(String[] args) {
        try {
            Properties props = new Properties();
            try (FileInputStream fis = new FileInputStream("config/red.properties")) {
                props.load(fis);
            }

            String host = props.getProperty("server.host", "127.0.0.1");
            int puerto = Integer.parseInt(props.getProperty("puerto.ssl", "8443"));
            //El truststore contiene el sertificado en el que confía el cliente
            System.setProperty("javax.net.ssl.trustStore", props.getProperty("ssl.truststore"));
            System.setProperty("javax.net.ssl.trustStorePassword", props.getProperty("ssl.truststore.password"));

            SSLSocketFactory sf = (SSLSocketFactory) SSLSocketFactory.getDefault();

            try (SSLSocket socket = (SSLSocket) sf.createSocket(host, puerto);
                 PrintWriter out = new PrintWriter(
                         new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                 BufferedReader in = new BufferedReader(
                         new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8)) {
                //Limita TLS, fija la espera de lectura en 10 segundos y negocia el cifrado
                socket.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
                socket.setSoTimeout(10_000);
                socket.startHandshake();

                System.out.println("Conexión segura establecida con " + host + ":" + puerto);
                System.out.println("Protocolo: " + socket.getSession().getProtocol()
                        + " | Cipher Suite: " + socket.getSession().getCipherSuite());
                System.out.println("Ejemplo:LOGIN|tesorero|123456  (escribe SALIR para terminar)");
                //ciclo peticion->respuesta 
                while (true) {
                    System.out.print("> ");
                    if (!scanner.hasNextLine()) break;
                    String mensaje = scanner.nextLine().trim();
                    if (mensaje.isEmpty()) continue;

                    out.println(mensaje);
                    String respuesta = in.readLine();
                    if (respuesta == null) {
                        System.out.println("El servidor cerró la conexión.");
                        break;
                    }
                    System.out.println("Servidor: " + respuesta);

                    if ("SALIR".equalsIgnoreCase(mensaje) || mensaje.toUpperCase().startsWith("LOGOUT|")) {
                        break;
                    }
                }
            }
        } catch (SSLException se) {
            System.err.println("Error de certificado o TLS: " + se.getMessage());
        } catch (SocketTimeoutException ste) {
            System.err.println("El servidor no respondió a tiempo.");
        } catch (IOException ioe) {
            System.err.println("Error de conexión SSL: " + ioe.getMessage());
        }
    }
}
