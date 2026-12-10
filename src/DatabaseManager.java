import java.io.FileInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class DatabaseManager {

    private final String url;
    private final String user;
    private final String password;

    //primero verificamos el driver y leemos los datos del archivo de configuración
    public DatabaseManager(String rutaConfig) throws IOException {
        Properties props = new Properties();

         try {
            Class.forName("org.postgresql.Driver");
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("El JAR de PostgreSQL no está en el classpath", e);
        }

        try (FileInputStream fis = new FileInputStream(rutaConfig)) {
            props.load(fis);
        }
        this.url = props.getProperty("db.url");
        this.user = props.getProperty("db.user");
        this.password = props.getProperty("db.password");

    }
    //se abre una conexion nueva
    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    //seguridad y transsacciones

    public static String hashPassword(String plainPassword) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = md.digest(plainPassword.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 no disponible", e);
        }
    }
    //registra una acción usando la conexion y la transacción recibida
    private void registrarAuditoria(Connection conn, Integer idUsuario, String canal, String accion) throws SQLException {
        String sql = "INSERT INTO auditoria_acciones (id_usuario, canal, accion) VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (idUsuario != null) {
                ps.setInt(1, idUsuario);
            } else {
                ps.setNull(1, Types.INTEGER);
            }
            ps.setString(2, canal);
            ps.setString(3, accion);
            ps.executeUpdate();
        }
    }
    //metodo que realiza un rollback silencioso que revierte la transacción sin ocultar el error original
    private void rollback(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ex) {
                System.err.println("Error al hacer rollback: " + ex.getMessage());
            }
        }
    }

    //Autenticacion y gestion de usuarios
    public String[] autenticarUsuario(String username, String plainPassword) throws SQLException {
        String sql = "SELECT id_usuario, rol, nombre_completo FROM usuarios " +
                     "WHERE username = ? AND password_hash = ? AND activo = TRUE";
        String passwordHash = hashPassword(plainPassword);

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, passwordHash);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int idUsuario = rs.getInt("id_usuario");
                    String rol = rs.getString("rol");
                    String nombre = rs.getString("nombre_completo");
                    registrarAuditoria(conn, idUsuario, "SSL", "Inicio de sesión exitoso");
                    return new String[]{String.valueOf(idUsuario), rol, nombre};
                }
            }
        }
        return null;
    }

    public int crearUsuario(int idSolicitante, String username, String plainPassword,
                            String nombreCompleto, String rol) throws SQLException {
        String sql = "INSERT INTO usuarios (username, password_hash, nombre_completo, rol) " +
                     "VALUES (?, ?, ?, ?) RETURNING id_usuario";
        Connection conn = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);

            int nuevoId;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username);
                ps.setString(2, hashPassword(plainPassword));
                ps.setString(3, nombreCompleto);
                ps.setString(4, rol);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    nuevoId = rs.getInt(1);
                }
            }

            registrarAuditoria(conn, idSolicitante, "SSL ", "Creó usuario ID " + nuevoId + " (" + rol + ")");
            conn.commit();
            return nuevoId;
        } catch (SQLException e) {
            rollback(conn);
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }
    // se puede cambiar el rol de un usuario, si no existe nos devuelve null
    public boolean cambiarRol(int idSuperusuario, int idObjetivo, String nuevoRol) throws SQLException {
        String sql = "UPDATE usuarios SET rol = ? WHERE id_usuario = ?";
        Connection conn = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);

            int filas;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, nuevoRol);
                ps.setInt(2, idObjetivo);
                filas = ps.executeUpdate();
            }

            if (filas > 0) {
                registrarAuditoria(conn, idSuperusuario, "SSL",
                        "Cambió rol de usuario " + idObjetivo + " a " + nuevoRol);
                conn.commit();
                return true;
            }
            conn.rollback();
            return false;
        } catch (SQLException e) {
            rollback(conn);
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

    //canal ssl/tls
    //Registra las aportaciones o los egresos, nos devuelve el id del movimiento y el saldo 
    public String registrarMovimiento(int idRegistradoPor, int idMiembro, String tipo,
                                      BigDecimal monto, String concepto) throws SQLException {
        String sqlInsert = "INSERT INTO movimientos_financieros " +
                           "(id_usuario, id_registrado_por, tipo, monto, concepto) " +
                           "VALUES (?, ?, ?, ?, ?) RETURNING id_movimiento";
        String sqlSaldo = "SELECT COALESCE(SUM(CASE WHEN tipo = 'APORTACION' THEN monto ELSE -monto END), 0) AS saldo " +
                          "FROM movimientos_financieros";

        Connection conn = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);

            int idMovimiento;
            try (PreparedStatement ps = conn.prepareStatement(sqlInsert)) {
                ps.setInt(1, idMiembro);
                ps.setInt(2, idRegistradoPor);
                ps.setString(3, tipo);
                ps.setBigDecimal(4, monto);
                ps.setString(5, concepto);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    idMovimiento = rs.getInt(1);
                }
            }

            BigDecimal saldoActual;
            try (PreparedStatement psSaldo = conn.prepareStatement(sqlSaldo);
                 ResultSet rsSaldo = psSaldo.executeQuery()) {
                rsSaldo.next();
                saldoActual = rsSaldo.getBigDecimal("saldo");
            }

            registrarAuditoria(conn, idRegistradoPor, "SSL",
                    tipo + " #" + idMovimiento + " por $" + monto + " (usuario " + idMiembro + ")");

            conn.commit();
            return idMovimiento + " | " + saldoActual.toPlainString();
        } catch (SQLException e) {
            rollback(conn);
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }
    // nos da el balance del saldo con los ingresos y egresos
    public String consultarBalance() throws SQLException {
        String sql = "SELECT " +
                     "COALESCE(SUM(CASE WHEN tipo = 'APORTACION' THEN monto ELSE 0 END), 0) AS ingresos, " +
                     "COALESCE(SUM(CASE WHEN tipo = 'EGRESO' THEN monto ELSE 0 END), 0) AS egresos " +
                     "FROM movimientos_financieros";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            BigDecimal ingresos = rs.getBigDecimal("ingresos");
            BigDecimal egresos = rs.getBigDecimal("egresos");
            BigDecimal saldo = ingresos.subtract(egresos);
            return ingresos.toPlainString() + " | " + egresos.toPlainString() + " | " + saldo.toPlainString();
        }
    }
        //publica un evento o aviso la fecha puede ser null
    public int crearEventoOAviso(int idAutor, String tipo, String titulo,
                                 String descripcion, Timestamp fechaEvento) throws SQLException {
        String sql = "INSERT INTO avisos_eventos (id_autor, tipo, titulo, descripcion, fecha_evento) " +
                     "VALUES (?, ?, ?, ?, ?) RETURNING id_evento";
        Connection conn = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);

            int idGenerado;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idAutor);
                ps.setString(2, tipo);
                ps.setString(3, titulo);
                ps.setString(4, descripcion);
                if (fechaEvento != null) {
                    ps.setTimestamp(5, fechaEvento);
                } else {
                    ps.setNull(5, Types.TIMESTAMP);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    idGenerado = rs.getInt(1);
                }
            }

            registrarAuditoria(conn, idAutor, "TCP", "Publicó " + tipo + " #" + idGenerado + ": " + titulo);
            conn.commit();
            return idGenerado;
        } catch (SQLException e) {
            rollback(conn);
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }
    //Lista los eventos activos del más reciente al mas antiguo
    public List<String> listarEventosActivos() throws SQLException {
        String sql = "SELECT id_evento, tipo, titulo, COALESCE(TO_CHAR(fecha_evento, 'YYYY-MM-DD HH24:MI'), 'N/A') AS fecha " +
                     "FROM avisos_eventos WHERE estado = 'ACTIVO' ORDER BY fecha_creacion DESC";
        List<String> lista = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                lista.add(rs.getInt("id_evento") + ";" +
                          rs.getString("tipo") + ";" +
                          rs.getString("titulo") + ";" +
                          rs.getString("fecha"));
            }
        }
        return lista;
    }
    //Registra y actualiza las asistencias
    public void registrarAsistencia(int idEvento, int idUsuario, String estado) throws SQLException {
        String sql = "INSERT INTO asistencias (id_evento, id_usuario, estado) VALUES (?, ?, ?) " +
                     "ON CONFLICT (id_evento, id_usuario) DO UPDATE " +
                     "SET estado = EXCLUDED.estado, fecha_registro = CURRENT_TIMESTAMP";
        Connection conn = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idEvento);
                ps.setInt(2, idUsuario);
                ps.setString(3, estado);
                ps.executeUpdate();
            }

            registrarAuditoria(conn, idUsuario, "TCP", "Asistencia " + estado + " a evento #" + idEvento);
            conn.commit();
        } catch (SQLException e) {
            rollback(conn);
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

//consultas de canal
    public String obtenerResumenRapido() throws SQLException {
        String sql = "SELECT " +
                     "COUNT(*) FILTER (WHERE tipo = 'AVISO' AND estado = 'ACTIVO') AS avisos, " +
                     "COUNT(*) FILTER (WHERE tipo = 'EVENTO' AND estado = 'ACTIVO') AS eventos " +
                     "FROM avisos_eventos";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt("avisos") + " | " + rs.getInt("eventos");
        }
    }
}