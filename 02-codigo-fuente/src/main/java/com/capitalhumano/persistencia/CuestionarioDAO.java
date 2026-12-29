package com.capitalhumano.persistencia;

import com.capitalhumano.dto.Avance;
import com.capitalhumano.dto.ResultadoCuestionario;
import com.capitalhumano.modelo.BloqueCuestionario;
import com.capitalhumano.modelo.Cuestionario;
import com.capitalhumano.modelo.RespuestaCandidato;
import com.capitalhumano.modelo.Resultado;
import com.capitalhumano.modelo.Factor;
import com.capitalhumano.modelo.OpcionRespuesta;
import java.util.Date;
import java.util.List;

/** Operaciones de persistencia de cuestionarios, bloques, respuestas y resultados. */
public interface CuestionarioDAO {

    record ItemEmision(Long idPregunta, Factor factor, String texto, List<OpcionRespuesta> opciones,
                       int versionOpciones, int numeroBloque, int ordenGlobal, int ordenEnBloque) {
        public ItemEmision {
            opciones = List.copyOf(opciones);
        }
    }

    record Emision(Cuestionario cuestionario, List<ItemEmision> items) {}

    void guardar(Cuestionario q);

    void guardar(Cuestionario q, List<ItemEmision> items);

    boolean existeClave(String clave);

    boolean existe(long id);

    boolean tieneBloques(long id);

    Emision cargarPorClave(String clave);

    Cuestionario porClave(String clave);

    Cuestionario obtenerCuestionarioActivo(String tipoDoc, String nroDoc);

    List<Cuestionario> abiertos();

    List<Cuestionario> buscarCuestionariosCompletos(String codigoPuesto);

    List<Cuestionario> buscarCuestionariosPorEvaluaciones(List<Long> idsEvaluaciones);

    Integer contarCandidatosPorPuesto(String codigoPuesto);

    Integer contarCuestionariosPorPuesto(String codigoPuesto);

    Integer contarEvaluacionesCompletasPorPuesto(String codigoPuesto);

    List<Integer> versionesOpcionesActivas(Long idPregunta);

    void actualizarCuestionario(Cuestionario q);

    void iniciarConBloques(Cuestionario q, List<ItemEmision> items);

    void guardarRespuesta(Cuestionario q, int indice, RespuestaCandidato respuesta);

    void guardarBloque(BloqueCuestionario bloque, Date fecha);

    List<Resultado> guardarAvance(Cuestionario q, Avance avance,
                                  ResultadoCuestionario resumen, Runnable registrarEjecucion);

    List<Resultado> finalizar(Cuestionario q, Avance avance, ResultadoCuestionario resumen);
}
