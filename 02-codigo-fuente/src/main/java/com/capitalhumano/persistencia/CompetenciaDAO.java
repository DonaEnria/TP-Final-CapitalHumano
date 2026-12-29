package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.Competencia;
import java.util.List;

/** Operaciones de persistencia de competencias. */
public interface CompetenciaDAO {

    void crearCompetencia(Competencia competencia);

    void modificarCompetencia(Competencia competencia);

    void eliminarCompetencia(Long id);

    Competencia obtenerCompetencia(Long id);

    /** Búsqueda general, incluidas las competencias dadas de baja. */
    List<Competencia> buscarCompetencias(String nombre);

    /** Catálogo de CU020 y CU021. Sin nombre, devuelve todas las activas. */
    List<Competencia> buscarCompetenciasActivas(String nombre);
}
