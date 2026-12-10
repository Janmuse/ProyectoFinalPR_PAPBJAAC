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

    private final Map<String, Sesion> sesionesActivas = new ConcurrentHashMap<>();

    public String crearSesion(int idUsuario, String rol, String nombre) {
        String token = UUID.randomUUID().toString();
        sesionesActivas.put(token, new Sesion(idUsuario, rol, nombre));
        return token;
    }

    public Sesion validarToken(String token) {
        if (token == null || token.isBlank()) return null;
        return sesionesActivas.get(token);
    }

    public void invalidarUsuario(int idUsuario) {
    sesionesActivas.values().removeIf(s -> s.idUsuario == idUsuario);
    }

    public boolean cerrarSesion(String token) {
        return token != null && sesionesActivas.remove(token) != null;
    }

    public int contarActivos() {
        return sesionesActivas.size();
    }
}