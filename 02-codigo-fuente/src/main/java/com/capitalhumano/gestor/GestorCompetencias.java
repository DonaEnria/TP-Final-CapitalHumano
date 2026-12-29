package com.capitalhumano.gestor;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import com.capitalhumano.persistencia.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Gestiona las competencias del catálogo y las requeridas por un puesto. */
public class GestorCompetencias {
    private final CompetenciaDAO competenciaDAO;
    private final GestorFactores gestorFactor;
    private final GestorPreguntas gestorPreguntas;

    public GestorCompetencias(CompetenciaDAO competenciaDAO, GestorFactores gestorFactor,
                             GestorPreguntas gestorPreguntas) {
        if (competenciaDAO == null || gestorFactor == null || gestorPreguntas == null) {
            throw new IllegalArgumentException("Se requieren los gestores y DAO del catálogo de competencias.");
        }
        this.competenciaDAO = competenciaDAO;
        this.gestorFactor = gestorFactor;
        this.gestorPreguntas = gestorPreguntas;
    }

    public List<CompetenciaRequeridaDTO> buscarTodasLasCompetenciasPorPuesto(Puesto puestoSeleccionado) {
        if (puestoSeleccionado == null) throw new IllegalArgumentException("Debe seleccionar un puesto.");
        List<CompetenciaRequeridaDTO> resultado = new ArrayList<>();
        for (CompetenciaRequerida requerida : puestoSeleccionado.getCompetenciasRequeridas()) {
            Competencia asociada = requerida.getCompetencia();
            Competencia registrada = resolverCompetencia(asociada);
            resultado.add(new CompetenciaRequeridaDTO(
                    registrada.getId(), registrada.getNombre(), requerida.getPuntajeMinimo()));
        }
        return resultado;
    }

    /**
     * Una competencia es evaluable si está activa y posee al menos un factor activo
     * con dos o más preguntas activas (CU025 - flujo alternativo 9.A).
     */
    public List<CompetenciaRequeridaDTO> validarCompetencia(Puesto puesto) {
        if (puesto == null) throw new IllegalArgumentException("Debe seleccionar un puesto.");
        if (puesto.getCompetenciasRequeridas().isEmpty()) {
            throw new IllegalStateException("El puesto no tiene competencias requeridas configuradas.");
        }
        List<CompetenciaRequeridaDTO> noEvaluables = new ArrayList<>();
        for (CompetenciaRequerida requerida : puesto.getCompetenciasRequeridas()) {
            Competencia competencia = resolverCompetencia(requerida.getCompetencia());
            boolean evaluable = false;
            if (Boolean.TRUE.equals(competencia.getActivo())) {
                for (Factor factor : gestorFactor.buscarFactor(competencia)) {
                    if (gestorPreguntas.buscarPregunta(factor).size() >= 2) {
                        evaluable = true;
                        break;
                    }
                }
            }
            if (!evaluable) noEvaluables.add(new CompetenciaRequeridaDTO(
                    competencia.getId(), competencia.getNombre(), requerida.getPuntajeMinimo()));
        }
        return noEvaluables;
    }

    private Competencia resolverCompetencia(Competencia asociada) {
        if (asociada == null) {
            throw new IllegalArgumentException(
                "El puesto contiene una competencia inválida.");
        }

        if (asociada.getId() == null) {
            return asociada;
        }

        Competencia encontrada =
            competenciaDAO.obtenerCompetencia(asociada.getId());

        return encontrada != null ? encontrada : asociada;
    }

    /** CU020 y CU021 comparten la búsqueda del catálogo de competencias activas. */
    public List<Competencia> buscarCompetencias(String nombre) {
        return buscarCompetenciasActivas(competenciaDAO, nombre);
    }

    static List<Competencia> buscarCompetenciasActivas(CompetenciaDAO dao, String nombre) {
        return Collections.unmodifiableList(dao.buscarCompetenciasActivas(nombre));
    }

    /** Alias conservado para la pantalla JavaFX existente. */
    public List<Competencia> buscarCompetencia(String nombre) {
        return buscarCompetencias(nombre);
    }

    /** TODO: mantenimiento fuera del flujo CU025; reglas de alta pendientes de consensuar. */
    public void darDeAltaCompetencia(String codigo, String nombre, String descripcion) {
        throw new UnsupportedOperationException("Pendiente implementar el alta de competencias.");
    }

    /** TODO: mantenimiento fuera del flujo CU025. */
    public void modificarCompetencia(Competencia competencia, String nombre, String descripcion) {
        throw new UnsupportedOperationException("Pendiente implementar la modificación de competencias.");
    }

    /** TODO: mantenimiento fuera del flujo CU025; falta determinar política ante dependencias. */
    public void darDeBajaCompetencia(Competencia competencia) {
        throw new UnsupportedOperationException("Pendiente implementar la baja de competencias.");
    }
}
