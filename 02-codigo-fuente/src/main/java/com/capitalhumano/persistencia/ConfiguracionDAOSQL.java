package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.ConfiguracionSistema;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/** Implementación SQL de los parámetros generales y de cada cuestionario. */
public class ConfiguracionDAOSQL implements ConfiguracionDAO {

    private static final String SELECT_PARAMETROS = """
            SELECT c."idConfiguracionSistema", c."instruccionesCuestionario",
                   c."tiempoMaximoMinutos", c."cantidadAccesosMaximos"
            FROM "ConfiguracionSistema" c
            """;

    private final BaseSQL db;

    public ConfiguracionDAOSQL(BaseSQL db) {
        this.db = Objects.requireNonNull(db);
    }

    /** La configuración inicial es la que usa por defecto la tabla Cuestionario. */
    @Override
    public ConfiguracionSistema obtenerParametros() {
        return db.leer(SELECT_PARAMETROS + """
                WHERE c."idConfiguracionSistema" = 1
                """, this::mapearConfiguracion).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No se cargó la configuración del sistema."));
    }

    @Override
    public ConfiguracionSistema obtenerParametrosParaCuestionario(long idCuestionario) {
        return db.leer(SELECT_PARAMETROS + """
                JOIN "Cuestionario" q ON q."idConfiguracionSistema" = c."idConfiguracionSistema"
                WHERE q."idCuestionario" = ?
                """, this::mapearConfiguracion, idCuestionario).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No se encontró la configuración del cuestionario."));
    }

    @Override
    public void actualizarParametros(ConfiguracionSistema configuracion) {
        if (configuracion == null || configuracion.getId() == null) {
            throw new IllegalArgumentException("La configuración debe tener un identificador.");
        }
        int filas = db.ejecutar("""
                UPDATE "ConfiguracionSistema"
                SET "instruccionesCuestionario" = ?, "tiempoMaximoMinutos" = ?, "cantidadAccesosMaximos" = ?
                WHERE "idConfiguracionSistema" = ?
                """, configuracion.getInstruccionesCuestionario(), configuracion.getTiempoMaximoMinutos(),
                configuracion.getCantidadAccesosMaximos(), configuracion.getId());
        if (filas != 1) throw new IllegalArgumentException("La configuración indicada no existe.");
    }

    private ConfiguracionSistema mapearConfiguracion(ResultSet fila) throws SQLException {
        return new ConfiguracionSistema(fila.getLong("idConfiguracionSistema"),
                fila.getString("instruccionesCuestionario"), fila.getInt("tiempoMaximoMinutos"),
                fila.getInt("cantidadAccesosMaximos"));
    }
}
