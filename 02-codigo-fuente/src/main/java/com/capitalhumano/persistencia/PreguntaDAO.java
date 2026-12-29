package com.capitalhumano.persistencia;

import com.capitalhumano.dto.PreguntaDTO;
import com.capitalhumano.modelo.Competencia;
import com.capitalhumano.modelo.Factor;
import com.capitalhumano.modelo.OpcionRespuesta;
import com.capitalhumano.modelo.Pregunta;
import com.capitalhumano.modelo.TipoPregunta;
import java.util.List;

/** Operaciones de persistencia y consulta de preguntas. */
public interface PreguntaDAO {

    /** En CU020, null omite el filtro y una lista vacía indica que no hubo coincidencias. */
    List<PreguntaDTO> buscarParaGrilla(List<Long> idsCompetencias, List<Long> idsFactores,
                                       String nombrePregunta);

    Pregunta obtenerPregunta(Long idPregunta);

    List<Pregunta> buscarPregunta(Competencia competencia, Factor factor, String nombrePregunta);

    List<Pregunta> obtenerPreguntasPorFactor(Long idFactor);

    Long obtenerFactorEmitido(Long idPregunta);

    void crearPregunta(Pregunta pregunta);

    void modificarPregunta(Pregunta pregunta);

    void modificarPregunta(Pregunta pregunta, boolean nuevaVersion);

    void modificarPregunta(Pregunta pregunta, TipoPregunta tipo, String nombre, String enunciado,
                         String descripcion, List<OpcionRespuesta> opciones, boolean nuevaVersion);

    void eliminarPregunta(Long id, Runnable registrarAuditoria);

    void eliminarPregunta(Long id);
}
