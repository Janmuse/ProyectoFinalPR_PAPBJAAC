<<<<<<< HEAD
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class ClientePruebaTCP {
    public static void main(String[] args) {
        try (Socket socket = new Socket("127.0.0.1", 7000);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
             Scanner sc = new Scanner(System.in, StandardCharsets.UTF_8)) {

            System.out.println("Conectado a ServidorTCP (7000). Escribe comandos o SALIR:");
            while (true) {
                System.out.print("> ");
                String cmd = sc.nextLine();
                out.println(cmd);
                System.out.println("Servidor: " + in.readLine());
                if ("SALIR".equalsIgnoreCase(cmd.trim())) break;
            }
        } catch (IOException e) {
            System.err.println("Error TCP: " + e.getMessage());
        }
    }
=======
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class ClientePruebaTCP {
    public static void main(String[] args) {
        try (Socket socket = new Socket("127.0.0.1", 7000);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
             Scanner sc = new Scanner(System.in, StandardCharsets.UTF_8)) {

            System.out.println("Conectado a ServidorTCP (7000). Escribe comandos o SALIR:");
            while (true) {
                System.out.print("> ");
                String cmd = sc.nextLine();
                out.println(cmd);
                System.out.println("Servidor: " + in.readLine());
                if ("SALIR".equalsIgnoreCase(cmd.trim())) break;
            }
        } catch (IOException e) {
            System.err.println("Error TCP: " + e.getMessage());
        }
    }
>>>>>>> 1d212e1d834ace89857f2f62691114f3063ad263
}