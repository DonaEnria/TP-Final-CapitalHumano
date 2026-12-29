package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.CompetenciaRequerida;
import com.capitalhumano.modelo.Empresa;
import com.capitalhumano.modelo.Puesto;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Implementación SQL de puestos, su empresa y competencias requeridas. */
public class PuestoDAOSQL implements PuestoDAO {
    private static final String SELECT_PUESTOS = """
            SELECT codigo, nombre, descripcion, activo, empresa FROM app_puesto
            """;

    private final BaseSQL db;

    public PuestoDAOSQL(BaseSQL db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public void crearPuesto(Puesto puesto) {
        throw new UnsupportedOperationException("Pendiente implementar la persistencia de puestos.");
    }

    @Override
    public void modificarPuesto(Puesto puesto) {
        throw new UnsupportedOperationException("Pendiente implementar la modificación de puestos.");
    }

    @Override
    public void eliminarPuesto(String codigo) {
        throw new UnsupportedOperationException("Pendiente implementar la baja de puestos.");
    }

    @Override
    public List<Puesto> buscarPuestos(String codigo, String nombre, String empresa) {
        return db.leer(SELECT_PUESTOS + """
                WHERE activo
                  AND strpos(lower(codigo COLLATE pg_unicode_fast), lower(? COLLATE pg_unicode_fast)) > 0
                  AND strpos(lower(nombre COLLATE pg_unicode_fast), lower(? COLLATE pg_unicode_fast)) > 0
                  AND strpos(lower(empresa COLLATE pg_unicode_fast), lower(? COLLATE pg_unicode_fast)) > 0
                ORDER BY codigo
                """, this::mapearPuesto, filtro(codigo), filtro(nombre), filtro(empresa));
    }

    @Override
    public Puesto obtenerPuesto(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("El código del puesto es obligatorio.");
        }
        return db.leer(SELECT_PUESTOS + "WHERE codigo = ?", this::mapearPuesto, codigo.trim())
                .stream().findFirst().orElse(null);
    }

    private Puesto mapearPuesto(ResultSet fila) throws SQLException {
        String codigo = fila.getString("codigo");
        return new Puesto(codigo, fila.getString("nombre"), fila.getString("descripcion"),
                fila.getBoolean("activo"), new Empresa(fila.getString("empresa")), obtenerRequisitos(codigo));
    }

    private List<CompetenciaRequerida> obtenerRequisitos(String codigo) {
        return db.leer("""
                SELECT c.*, r.minimo FROM app_requisito r
                JOIN app_competencia c ON c.id = r.competencia
                WHERE r.puesto = ? ORDER BY c.id
                """, r -> new CompetenciaRequerida(CompetenciaDAOSQL.mapearCompetencia(r),
                r.getDouble("minimo")), codigo);
    }

    private static String filtro(String texto) {
        return texto == null ? "" : texto.trim();
    }
}
