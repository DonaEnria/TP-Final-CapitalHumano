package com.capitalhumano.dto;

import java.util.Objects;

/** Fila del CU020. El identificador permite recuperar el detalle al elegir una acción. */
public final class PreguntaDTO {
    private final Long id;
    private final String nombre;
    private final FactorDTO factor;

    public PreguntaDTO(Long id, String nombre, FactorDTO factor) {
        this.id = Objects.requireNonNull(id);
        this.nombre = Objects.requireNonNull(nombre);
        this.factor = Objects.requireNonNull(factor);
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public FactorDTO getFactor() { return factor; }
}
