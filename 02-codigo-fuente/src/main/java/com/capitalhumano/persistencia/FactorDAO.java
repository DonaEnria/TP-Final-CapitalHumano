package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.Factor;
import java.util.List;

/** Operaciones de persistencia y consulta de factores. */
public interface FactorDAO {

    void crearFactor(Factor factor);

    void modificarFactor(Factor factor);

    void eliminarFactor(Long id);

    List<Factor> obtenerFactoresPorCompetencia(Long idCompetencia);

    /**
     * Busca factores activos de competencias activas por nombre parcial y/o competencia.
     * Una lista nula permite buscar solo por nombre. Una lista vacía indica que
     * ninguna competencia coincidió. Sin criterios devuelve una lista vacía.
     */
    List<Factor> obtenerFactoresPorCompetencia(List<Long> idsCompetencias, String nombreFactor);
}
