package com.capitalhumano.gestor;

import com.capitalhumano.dto.OpcionRespuestaDTO;
import com.capitalhumano.dto.PreguntaDTO;
import com.capitalhumano.modelo.OpcionRespuesta;
import com.capitalhumano.modelo.TipoPregunta;
import com.capitalhumano.persistencia.OpcionRespuestaDAO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Controlador de consulta y mantenimiento del catálogo de opciones. */
public class GestorOpcionesRespuesta {
    static final int MINIMO_OPCIONES = 2;
    private final OpcionRespuestaDAO opcionRespuestaDAO;

    public GestorOpcionesRespuesta(OpcionRespuestaDAO opcionRespuestaDAO) {
        if (opcionRespuestaDAO == null) {
            throw new IllegalArgumentException("OpcionRespuestaDAO es obligatorio.");
        }
        this.opcionRespuestaDAO = opcionRespuestaDAO;
    }

    /** Las opciones emitidas son históricas. Una edición conserva la versión o crea otra completa. */
    public static boolean requiereNuevaVersion(List<OpcionRespuesta> vigentes, List<OpcionRespuesta> propuestas) {
        if (vigentes.size() != propuestas.size()) return true;
        var ordenadas = propuestas.stream().sorted(Comparator.comparing(OpcionRespuesta::getOrden)).toList();
        for (int i = 0; i < vigentes.size(); i++) {
            var a = vigentes.get(i);
            var b = ordenadas.get(i);
            if (!Objects.equals(a.getTexto(), b.getTexto()) || !Objects.equals(a.getPuntaje(), b.getPuntaje())
                    || !Objects.equals(a.getOrden(), b.getOrden())) return true;
        }
        return false;
    }

    /** CU021: cada pregunta de origen identifica un conjunto de opciones vigentes. */
    public List<PreguntaDTO> buscarConjuntos() {
        return opcionRespuestaDAO.buscarConjuntos(MINIMO_OPCIONES);
    }

    public List<OpcionRespuesta> opcionesParaAlta(long idPreguntaOrigen) {
        if (idPreguntaOrigen <= 0) return List.of();
        return conjuntoParaAlta(opcionRespuestaDAO.obtenerOpcionesPorPregunta(idPreguntaOrigen));
    }

    /** Compatibilidad con los consumidores que todavía seleccionan solo el tipo. */
    public List<OpcionRespuesta> opcionesParaAlta(TipoPregunta tipo) {
        if (tipo == null) return List.of();
        return conjuntoParaAlta(opcionRespuestaDAO.obtenerOpcionesPorTipo(tipo));
    }

    private static List<OpcionRespuesta> conjuntoParaAlta(List<OpcionRespuesta> opciones) {
        // La relación ofrece del DER exige al menos dos alternativas.
        return opciones.size() < MINIMO_OPCIONES ? List.of() : List.copyOf(opciones);
    }

    /** Entrega al formulario una copia editable de las ponderaciones del conjunto. */
    public List<OpcionRespuestaDTO> opcionesParaGrilla(long idPreguntaOrigen) {
        return opcionesParaAlta(idPreguntaOrigen).stream()
                .map(o -> new OpcionRespuestaDTO(o.getId(), o.getTexto(), o.getPuntaje(), o.getOrden()))
                .toList();
    }

    /** El catálogo aporta los datos de cada opción y la grilla solo modifica el puntaje. */
    static List<OpcionRespuesta> aplicarPonderaciones(List<OpcionRespuesta> vigentes,
                                                     List<OpcionRespuestaDTO> filas) {
        String aviso = "Las opciones de respuesta cambiaron. Volvé a seleccionar la respuesta.";
        if (filas == null || vigentes.size() < MINIMO_OPCIONES || filas.size() != vigentes.size()) {
            throw new IllegalArgumentException(aviso);
        }

        List<OpcionRespuesta> seleccion = new ArrayList<>(vigentes.size());
        for (int i = 0; i < vigentes.size(); i++) {
            OpcionRespuesta original = vigentes.get(i);
            OpcionRespuestaDTO fila = filas.get(i);
            if (fila == null || !fila.getId().equals(original.getId())
                    || !fila.getOrden().equals(original.getOrden())
                    || !fila.getTexto().equals(original.getTexto())) {
                throw new IllegalArgumentException(aviso);
            }
            seleccion.add(new OpcionRespuesta(original.getId(), original.getTexto(), fila.getPuntaje(),
                    original.getOrden(), original.getActivo()));
        }
        return seleccion;
    }

    /** Búsqueda por texto de las opciones vigentes. */
    public List<OpcionRespuesta> buscarOpciones(String nombre) {
        return opcionRespuestaDAO.buscarOpciones(nombre);
    }

    /** TODO: mantenimiento de opciones fuera del CU021. */
    public void darDeAltaOpcion(String nombre, String descripcion,
                                List<OpcionRespuesta> opciones) {
        throw new UnsupportedOperationException("Pendiente implementar el alta de opciones.");
    }

    /** TODO: mantenimiento de opciones fuera del CU021. */
    public void modificarOpcion(OpcionRespuesta opcion, String descripcion) {
        throw new UnsupportedOperationException("Pendiente implementar la modificación de opciones.");
    }

    /** TODO: mantenimiento de opciones fuera del CU021. */
    public void darDeBajaOpcion(OpcionRespuesta opcion) {
        throw new UnsupportedOperationException("Pendiente implementar la baja de opciones.");
    }
}
