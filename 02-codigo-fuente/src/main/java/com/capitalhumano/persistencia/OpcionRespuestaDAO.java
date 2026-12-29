package com.capitalhumano.persistencia;

import com.capitalhumano.dto.PreguntaDTO;
import com.capitalhumano.modelo.OpcionRespuesta;
import com.capitalhumano.modelo.TipoPregunta;
import java.util.List;

/** Operaciones de consulta y mantenimiento de opciones de respuesta. */
public interface OpcionRespuestaDAO {

    List<OpcionRespuesta> buscarOpciones(String nombre);

    /** Una fila por pregunta de origen, con el ID para consultar sus opciones vigentes. */
    List<PreguntaDTO> buscarConjuntos(int minimoOpciones);

    /** Consulta por tipo para los consumidores que aún no seleccionan una pregunta de origen. */
    List<OpcionRespuesta> obtenerOpcionesPorTipo(TipoPregunta tipo);

    /** Alternativas vigentes de un único conjunto, ordenadas para la grilla. */
    List<OpcionRespuesta> obtenerOpcionesPorPregunta(long idPregunta);

    List<OpcionRespuesta> obtenerOpcionesPorVersion(long idPregunta, int version);

    /** Guarda una nueva versión completa de las opciones de la pregunta. */
    List<OpcionRespuesta> guardarOpciones(long idPregunta, List<OpcionRespuesta> opciones);

    void crearOpcionRespuesta(OpcionRespuesta opcion);

    void modificarOpcionRespuesta(OpcionRespuesta opcion);

    void eliminarOpcionRespuesta(Long id);
}
