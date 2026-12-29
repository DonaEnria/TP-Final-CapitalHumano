package com.capitalhumano.dto;

import com.capitalhumano.modelo.Resultado;
import java.util.List;
import java.util.Set;

/**
 * Datos de los resultados calculados para un cuestionario.
 */
public record ResultadoCuestionario(
    List<Resultado> competencias,
    double obtenido,
    double requerido,
    Set<Long> competenciasAprobadas
) {

    public boolean cumplimiento() {
        return !competencias.isEmpty()
            && competenciasAprobadas.size() == competencias.size();
    }
}