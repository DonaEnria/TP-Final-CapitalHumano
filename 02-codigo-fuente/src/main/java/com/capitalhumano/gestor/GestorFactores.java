package com.capitalhumano.gestor;
import com.capitalhumano.modelo.Competencia;
import com.capitalhumano.modelo.Factor;
import com.capitalhumano.persistencia.CompetenciaDAO;
import com.capitalhumano.persistencia.FactorDAO;
import java.util.List;

/** Búsqueda de factores para el catálogo de preguntas y la evaluación de puestos. */
public class GestorFactores {
    private final FactorDAO factorDAO;
    private final CompetenciaDAO competenciaDAO;

    public GestorFactores(FactorDAO factorDAO) {
        this(factorDAO, null);
    }

    /**
     * Constructor completo para búsquedas del CU021 por nombre de competencia.
     * El constructor de un solo DAO se conserva para los usos existentes de CU025.
     */
    public GestorFactores(FactorDAO factorDAO, CompetenciaDAO competenciaDAO) {
        if (factorDAO == null) throw new IllegalArgumentException("FactorDAO es obligatorio.");
        this.factorDAO = factorDAO;
        this.competenciaDAO = competenciaDAO;
    }

    public List<Factor> buscarFactor(Competencia competencia) {
        if (competencia == null || competencia.getId() == null
                || !Boolean.TRUE.equals(competencia.getActivo())) return List.of();
        return factorDAO.obtenerFactoresPorCompetencia(List.of(competencia.getId()), null);
    }

    /**
     * CU020 puede omitir la competencia (null) si se indicó un factor.
     * En CU021 la competencia seleccionada debe tener un nombre válido.
     */
    public List<Factor> buscarFactor(String nombreCompetencia, String nombreFactor) {
        if (nombreCompetencia == null && nombreFactor != null && !nombreFactor.isBlank()) {
            return factorDAO.obtenerFactoresPorCompetencia(null, nombreFactor);
        }
        if (nombreCompetencia == null || nombreCompetencia.isBlank()) {
            throw new IllegalArgumentException("Debe indicar el nombre de la competencia.");
        }
        if (competenciaDAO == null) {
            throw new IllegalStateException(
                    "Para buscar factores por nombre debe configurarse CompetenciaDAO.");
        }

        List<Long> idsCompetencias = GestorCompetencias.buscarCompetenciasActivas(
                competenciaDAO, nombreCompetencia).stream().map(Competencia::getId).toList();
        return factorDAO.obtenerFactoresPorCompetencia(idsCompetencias, nombreFactor);
    }

    /** TODO: mantenimiento de factores, operación fuera de CU025. */
    public void darDeAltaFactor(String codigo, String nombre, String descripcion,
                                Competencia competencia, Integer nroOrden) {
        throw new UnsupportedOperationException("Pendiente implementar el alta de factores.");
    }

    /** TODO: mantenimiento de factores, operación fuera de CU025. */
    public void modificarFactor(Factor factor, String nombre, String descripcion,
                                Competencia competencia, Integer nroOrden) {
        throw new UnsupportedOperationException("Pendiente implementar la modificación de factores.");
    }

    /** TODO: mantenimiento de factores, operación fuera de CU025. */
    public void darDeBajaFactor(Factor factor) {
        throw new UnsupportedOperationException("Pendiente implementar la baja de factores.");
    }
}
