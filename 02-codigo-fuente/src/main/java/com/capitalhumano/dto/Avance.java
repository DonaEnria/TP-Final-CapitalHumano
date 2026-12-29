package com.capitalhumano.dto;

import com.capitalhumano.modelo.EstadoCuestionario;
import java.util.Date;

/**
 * Datos correspondientes al avance de un cuestionario.
 */
public record Avance(
    EstadoCuestionario estado,
    Date inicio,
    Date fin,
    Date ultimoIngreso,
    int accesos,
    int posicion,
    Date fechaCambio,
    Date instante,
    Integer bloque,
    String accion
) {}