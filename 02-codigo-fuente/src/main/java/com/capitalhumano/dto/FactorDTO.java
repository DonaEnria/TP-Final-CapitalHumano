package com.capitalhumano.dto;

import java.util.Objects;

/** Factor y competencia de una fila del catálogo de preguntas. */
public final class FactorDTO {
    private final String nombre;
    private final CompetenciaDTO competencia;

    public FactorDTO(String nombre, CompetenciaDTO competencia) {
        this.nombre = Objects.requireNonNull(nombre);
        this.competencia = Objects.requireNonNull(competencia);
    }

    public String getNombre() { return nombre; }
    public CompetenciaDTO getCompetencia() { return competencia; }
}
