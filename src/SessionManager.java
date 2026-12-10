import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SessionManager {

    public static class Sesion {
        public final int idUsuario;
        public final String rol;
        public final String nombre;

        public Sesion(int idUsuario, String rol, String nombre) {
            this.idUsuario = idUsuario;
            this.rol = rol;
            this.nombre = nombre;
        }
    }
    //Utilizamos concurrentHashMap porque nos permite el acceso seguro desde varios hilos
    private final Map<String, Sesion> sesionesActivas = new ConcurrentHashMap<>();
    //Creamos una sesión y nos va a devolver su token aleatorio mediante UUID
    public String crearSesion(int idUsuario, String rol, String nombre) {
        String token = UUID.randomUUID().toString();
        sesionesActivas.put(token, new Sesion(idUsuario, rol, nombre));
        return token;
    }
    //Verificamos la sesion del token, en caso de no ser válido nos devuelve null
    public Sesion validarToken(String token) {
        if (token == null || token.isBlank()) return null;
        return sesionesActivas.get(token);
    }
    //Cierra todas las sesiones de un usuario
    public void invalidarUsuario(int idUsuario) {
    sesionesActivas.values().removeIf(s -> s.idUsuario == idUsuario);
    }
    // Cierra una sesión y nos devuelve true si existía
    public boolean cerrarSesion(String token) {
        return token != null && sesionesActivas.remove(token) != null;
    }
    // Devolvemos el número de sesiones registradas
    public int contarActivos() {
        return sesionesActivas.size();
    }
}