package com.capitalhumano.modelo;
import java.util.Date;

/** Respuesta a una pregunta, asociada a la opción elegida por el candidato. */
public class RespuestaCandidato {
    private Long id;
    private Date fechaRespuesta;
    private final Pregunta pregunta;
    private final OpcionRespuesta opcionSeleccionada;

    public RespuestaCandidato(Pregunta pregunta, OpcionRespuesta opcionSeleccionada) {
        if (pregunta == null || opcionSeleccionada == null
                || !pregunta.getOpciones().contains(opcionSeleccionada)) {
            throw new IllegalArgumentException("La pregunta y una de sus opciones son obligatorias.");
        }
        this.pregunta = pregunta;
        this.opcionSeleccionada = opcionSeleccionada;
    }

    public Long getId() { return id; }
    public Date getFechaRespuesta() {
        return fechaRespuesta == null ? null : new Date(fechaRespuesta.getTime());
    }
    public Pregunta getPregunta() { return pregunta; }
    public OpcionRespuesta getOpcionSeleccionada() { return opcionSeleccionada; }

    /** Asigna el identificador y la fecha devueltos por PostgreSQL. */
    public void registrar(long id, Date fechaRespuesta) {
        this.id = id;
        this.fechaRespuesta = fechaRespuesta == null ? null : new Date(fechaRespuesta.getTime());
    }
}
