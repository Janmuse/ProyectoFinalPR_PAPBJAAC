<<<<<<< HEAD
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ServidorPrincipal {

    public static void main(String[] args) {
        String rutaConfig = "config/red.properties";
        try {
            DatabaseManager db = new DatabaseManager(rutaConfig);
            SessionManager sessionManager = new SessionManager();
            ExecutorService pool = Executors.newCachedThreadPool();

            EmisorMulticast emisorMulticast = new EmisorMulticast(rutaConfig, db);
            ServidorSSL servidorSSL = new ServidorSSL(rutaConfig, db, sessionManager, pool);
            ServidorTCP servidorTCP = new ServidorTCP(rutaConfig, db, sessionManager, emisorMulticast, pool);

            pool.execute(emisorMulticast);
            pool.execute(servidorSSL);
            pool.execute(servidorTCP);

            System.out.println("Servidor integrador (SSL + TCP + MULTICAST)");
        } catch (IOException e) {
            System.err.println("Error fatal al iniciar servicios: " + e.getMessage());
        }
    }
}
=======
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ServidorPrincipal {

    public static void main(String[] args) {
        String rutaConfig = "config/red.properties";
        try {
            DatabaseManager db = new DatabaseManager(rutaConfig);
            SessionManager sessionManager = new SessionManager();
            ExecutorService pool = Executors.newCachedThreadPool();

            EmisorMulticast emisorMulticast = new EmisorMulticast(rutaConfig, db);
            ServidorSSL servidorSSL = new ServidorSSL(rutaConfig, db, sessionManager, pool);
            ServidorTCP servidorTCP = new ServidorTCP(rutaConfig, db, sessionManager, emisorMulticast, pool);
            ServidorUDPUnicast servidorUDP = new ServidorUDPUnicast(rutaConfig, db, sessionManager);

            pool.execute(emisorMulticast);
            pool.execute(servidorSSL);
            pool.execute(servidorTCP);
            pool.execute(servidorUDP);
            
            System.out.println("Servidor integrador (SSL + TCP + MULTICAST + UNICAST)");
        } catch (IOException e) {
            System.err.println("Error fatal al iniciar servicios: " + e.getMessage());
        }
    }
}
>>>>>>> 1d212e1d834ace89857f2f62691114f3063ad263
