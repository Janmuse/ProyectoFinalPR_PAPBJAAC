-- Tabla de usuarios y roles de la comunidad
CREATE TABLE usuarios (
    id_usuario      SERIAL PRIMARY KEY,
    username        VARCHAR(50)  NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    nombre_completo VARCHAR(100) NOT NULL,
    rol             VARCHAR(20)  NOT NULL CHECK (rol IN ('SUPERUSUARIO', 'ADMIN', 'SECRETARIO', 'TESORERO', 'INTEGRANTE')),
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    fecha_registro  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Tabla de avisos y eventos (gestionada por Secretario / Admin / Superusuarios)
CREATE TABLE avisos_eventos (
    id_evento       SERIAL PRIMARY KEY,
    id_autor        INT          NOT NULL REFERENCES usuarios(id_usuario) ON DELETE RESTRICT,
    tipo            VARCHAR(15)  NOT NULL CHECK (tipo IN ('AVISO', 'EVENTO')),
    titulo          VARCHAR(120) NOT NULL,
    descripcion     TEXT         NOT NULL,
    fecha_evento    TIMESTAMP    NULL,
    estado          VARCHAR(15)  NOT NULL DEFAULT 'ACTIVO' CHECK (estado IN ('ACTIVO', 'CANCELADO', 'FINALIZADO')),
    fecha_creacion  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Tabla de registro de asistencias a eventos
CREATE TABLE asistencias (
    id_asistencia   SERIAL PRIMARY KEY,
    id_evento       INT         NOT NULL REFERENCES avisos_eventos(id_evento) ON DELETE CASCADE,
    id_usuario      INT         NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    estado          VARCHAR(15) NOT NULL CHECK (estado IN ('CONFIRMADA', 'ASISTIO', 'CANCELADA')),
    fecha_registro  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_asistencia_evento_usuario UNIQUE (id_evento, id_usuario)
);

-- Tabla de movimientos financieros (gestionada por Tesorero / Superusuarios)
CREATE TABLE movimientos_financieros (
    id_movimiento     SERIAL PRIMARY KEY,
    id_usuario        INT            NOT NULL REFERENCES usuarios(id_usuario) ON DELETE RESTRICT,
    id_registrado_por INT            NOT NULL REFERENCES usuarios(id_usuario) ON DELETE RESTRICT,
    tipo              VARCHAR(15)    NOT NULL CHECK (tipo IN ('APORTACION', 'EGRESO')),
    monto             NUMERIC(10, 2) NOT NULL CHECK (monto > 0),
    concepto          VARCHAR(200)   NOT NULL,
    fecha_movimiento  TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Tabla de auditoría de acciones por canal de red
CREATE TABLE auditoria_acciones (
    id_log      SERIAL PRIMARY KEY,
    id_usuario  INT          NULL REFERENCES usuarios(id_usuario) ON DELETE SET NULL,
    canal       VARCHAR(20)  NOT NULL CHECK (canal IN ('SSL', 'TCP', 'UDP_UNICAST', 'MULTICAST')),
    accion      VARCHAR(150) NOT NULL,
    fecha       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indices para consultas frecuentes
CREATE INDEX idx_avisos_estado       ON avisos_eventos(estado);
CREATE INDEX idx_asistencias_evento  ON asistencias(id_evento);
CREATE INDEX idx_movimientos_usuario ON movimientos_financieros(id_usuario);
CREATE INDEX idx_auditoria_fecha     ON auditoria_acciones(fecha);
