package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.RegistroAuditoria;
import com.capitalhumano.modelo.RegistroEjecucion;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Guarda las operaciones de auditoría y los eventos de cuestionario en PostgreSQL. */
public class AuditoriaDAOSQL implements AuditoriaDAO {

    private final BaseSQL db;

    public AuditoriaDAOSQL(BaseSQL db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public void registrarAuditoria(RegistroAuditoria registro) {
        if (registro == null) {
            throw new IllegalArgumentException(
                "El registro de auditoría es obligatorio.");
        }

        db.ejecutar("""
            INSERT INTO "RegistroAuditoria"
                ("fechaHora", "detalleOperacion", "entidadAfectada")
            VALUES (?, ?, ?)
            """,
            BaseSQL.milis(registro.getFechaHora()),
            registro.getDetalleOperacion(),
            registro.getEntidadAfectada()
        );
    }

    @Override
    public void registrarEjecucion(RegistroEjecucion registro) {
        if (registro == null || registro.getIdCuestionario() == null) {
            throw new IllegalArgumentException(
                "El registro de ejecución debe indicar un cuestionario.");
        }

        db.ejecutar("""
            INSERT INTO "RegistroEjecucion"
                ("idCuestionario", accion, "fechaHora", detalle)
            VALUES (?, ?, ?, ?)
            """,
            registro.getIdCuestionario(),
            registro.getAccion(),
            BaseSQL.milis(registro.getFechaHora()),
            registro.getDetalle()
        );
    }

    @Override
    public List<RegistroAuditoria> obtenerAuditorias() {
        return db.leer("""
            SELECT "fechaHora", "detalleOperacion", "entidadAfectada"
            FROM "RegistroAuditoria"
            ORDER BY "idRegistroAuditoria"
            """, AuditoriaDAOSQL::mapearAuditoria);
    }

    private static RegistroAuditoria mapearAuditoria(ResultSet fila) throws SQLException {
        return new RegistroAuditoria(
            BaseSQL.fecha(fila, "fechaHora"),
            fila.getString("detalleOperacion"),
            fila.getString("entidadAfectada")
        );
    }
}
