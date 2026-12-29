package com.capitalhumano.gestor;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import com.capitalhumano.servicio.*;
import com.capitalhumano.persistencia.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Controlador de gestión de preguntas (CU020 y altas invocadas por CU021). */
public class GestorPreguntas {
    // Límites del formulario de alta del CU021.
    private static final int MAX_NOMBRE_ALTA = 100;
    private static final int MAX_ENUNCIADO_ALTA = 500;
    private static final int MAX_DESCRIPCION_ALTA = 1000;

    private static final int MAX_NOMBRE_PREGUNTA = 50;
    private static final int MAX_ENUNCIADO = 250;
    private static final int MAX_DESCRIPCION = 500;

    private final PreguntaDAO preguntaDAO;
    private final IProveedorIA proveedorIA;
    private final ServicioAuditoria servicioAuditoria;
    private final String usuarioActual;

    public GestorPreguntas(PreguntaDAO preguntaDAO) {
        this(preguntaDAO, null, null, null);
    }

    public GestorPreguntas(PreguntaDAO preguntaDAO, IProveedorIA proveedorIA) {
        this(preguntaDAO, proveedorIA, null, null);
    }

    public GestorPreguntas(PreguntaDAO preguntaDAO, IProveedorIA proveedorIA,
                           ServicioAuditoria servicioAuditoria, String usuarioActual) {
        if (preguntaDAO == null) {
            throw new IllegalArgumentException("PreguntaDAO es obligatorio.");
        }
        this.preguntaDAO = preguntaDAO;
        this.proveedorIA = proveedorIA;
        this.servicioAuditoria = servicioAuditoria;
        this.usuarioActual = usuarioActual;
    }

    /**
     * CU020: resuelve los textos de la pantalla antes de buscar por entidades.
     * Los gestores se reciben en la operación porque GestorCompetencias ya utiliza
     * GestorPreguntas para validar la evaluabilidad de un puesto.
     */
    public List<PreguntaDTO> buscarPorCriterios(String nombreCompetencia, String nombreFactor,
                                                String nombrePregunta, GestorCompetencias competencias,
                                                GestorFactores factores) {
        String criterioCompetencia = nombreCompetencia == null || nombreCompetencia.isBlank()
                ? null : nombreCompetencia.strip();
        if (nombreFactor != null && !nombreFactor.isBlank()) {
            // El gestor de factores ya aplica el criterio de competencia cuando está presente.
            List<Long> idsFactores = factores.buscarFactor(criterioCompetencia, nombreFactor)
                    .stream().map(Factor::getId).toList();
            return preguntaDAO.buscarParaGrilla(null, idsFactores, nombrePregunta);
        }
        if (criterioCompetencia != null) {
            List<Long> idsCompetencias = competencias.buscarCompetencias(criterioCompetencia)
                    .stream().map(Competencia::getId).toList();
            return preguntaDAO.buscarParaGrilla(idsCompetencias, null, nombrePregunta);
        }
        validarCriterios(null, null, nombrePregunta);
        return preguntaDAO.buscarParaGrilla(null, null, nombrePregunta);
    }

    /** Recupera el detalle únicamente cuando una acción lo requiere. */
    public Pregunta obtenerPregunta(Long idPregunta) {
        if (idPregunta == null) throw new IllegalArgumentException("Debe seleccionar una pregunta.");
        Pregunta pregunta = preguntaDAO.obtenerPregunta(idPregunta);
        if (pregunta == null) {
            throw new IllegalStateException("La pregunta ya no está disponible. Volvé a buscar.");
        }
        return pregunta;
    }

    /** Búsqueda por entidades del diagrama. */
    public List<Pregunta> buscarPregunta(Competencia competencia, Factor factor,
                                         String nombrePregunta) {
        validarCriterios(competencia, factor, nombrePregunta);
        return preguntaDAO.buscarPregunta(competencia, factor, nombrePregunta);
    }

    private void validarCriterios(Competencia competencia, Factor factor, String nombrePregunta) {
        if (competencia == null && factor == null && (nombrePregunta == null || nombrePregunta.isBlank())) {
            throw new IllegalArgumentException("Ingrese al menos un criterio de búsqueda.");
        }

        if (competencia != null && !Boolean.TRUE.equals(competencia.getActivo())) {
            throw new IllegalArgumentException("La competencia seleccionada no está activa.");
        }
        if (factor != null && !Boolean.TRUE.equals(factor.getActivo())) {
            throw new IllegalArgumentException("El factor seleccionado no está activo.");
        }
        if (competencia != null && factor != null
                && (factor.getCompetencia() == null
                || !Objects.equals(factor.getCompetencia().getId(), competencia.getId()))) {
            throw new IllegalArgumentException("El factor no pertenece a la competencia seleccionada.");
        }
    }

    /** Búsqueda por factor usada en la validación de evaluabilidad de CU025. */
    public List<Pregunta> buscarPregunta(Factor factor) {
        if (factor == null || factor.getId() == null) {
            throw new IllegalArgumentException("Debe seleccionar un factor registrado.");
        }
        List<Pregunta> activas = new ArrayList<>();
        for (Pregunta pregunta : preguntaDAO.obtenerPreguntasPorFactor(factor.getId())) {
            if (Boolean.TRUE.equals(pregunta.getActivo())) activas.add(pregunta);
        }
        return activas;
    }

    /** Permite preseleccionar el tipo en el asistente sin enviar la pregunta a la pantalla. */
    public TipoPregunta tipoDeConjunto(long idPreguntaOrigen) {
        return obtenerPregunta(idPreguntaOrigen).getTipo();
    }

    /** El tipo y las opciones se recuperan juntos de la pregunta elegida en el CU021. */
    public void darDeAltaPregunta(Competencia competencia, Factor factor, String nombre,
                                  String enunciado, String descripcion, List<OpcionRespuestaDTO> filas,
                                  long idPreguntaOrigen) {
        Pregunta origen = obtenerPregunta(idPreguntaOrigen);
        List<OpcionRespuesta> opciones = GestorOpcionesRespuesta.aplicarPonderaciones(origen.getOpciones(), filas);
        darDeAltaPregunta(competencia, factor, nombre, enunciado, descripcion, opciones, origen.getTipo());
    }

    /** Alta definida por el diagrama de clases; recibe el tipo explícito. */
    public void darDeAltaPregunta(Competencia competencia, Factor factor, String nombre,
                                  String enunciado, String descripcion,
                                  List<OpcionRespuesta> opciones, TipoPregunta tipoPregunta) {
        String nombreAlta = textoAlta(nombre);
        String enunciadoAlta = textoAlta(enunciado);
        String descripcionAlta = textoAlta(descripcion);
        validarDatosAlta(competencia, factor, nombreAlta, enunciadoAlta, descripcionAlta,
                opciones, tipoPregunta);
        validarCompetenciaYFactor(competencia, factor);
        validarOpcionesAlta(opciones);

        // Filtrar primero por nombre ocultaría un enunciado repetido con otro nombre.
        Set<String> duplicados = camposDuplicados(competencia, factor, null, nombreAlta, enunciadoAlta);
        if (!duplicados.isEmpty()) {
            throw new IllegalArgumentException("Ya existe una coincidencia de "
                    + String.join(" y ", duplicados) + " para la competencia y el factor seleccionados.");
        }

        Pregunta pregunta = new Pregunta(null, nombreAlta, enunciadoAlta, descripcionAlta,
                true, tipoPregunta, competencia, factor, opciones);
        preguntaDAO.crearPregunta(pregunta);
    }

    private static String textoAlta(String texto) {
        return texto == null ? "" : texto.strip().toUpperCase(Locale.ROOT);
    }

    private void validarDatosAlta(Competencia competencia, Factor factor, String nombre,
                                  String enunciado, String descripcion, List<OpcionRespuesta> opciones,
                                  TipoPregunta tipoPregunta) {
        List<String> omisiones = new ArrayList<>();
        if (competencia == null || competencia.getId() == null) omisiones.add("Competencia");
        if (factor == null || factor.getId() == null) omisiones.add("Factor");
        if (nombre.isEmpty()) omisiones.add("Nombre de Pregunta");
        if (enunciado.isEmpty()) omisiones.add("Pregunta / enunciado");
        if (tipoPregunta == null) omisiones.add("Tipo de pregunta");
        if (opciones == null || opciones.isEmpty()) {
            omisiones.add("Opción de Respuesta");
        } else {
            for (int i = 0; i < opciones.size(); i++) {
                OpcionRespuesta opcion = opciones.get(i);
                if (opcion == null || opcion.getId() == null || opcion.getOrden() == null
                        || opcion.getTexto() == null || opcion.getTexto().isBlank()) {
                    omisiones.add("Opción " + (i + 1));
                }
                if (opcion != null && opcion.getPuntaje() == null) {
                    omisiones.add("Ponderación de la opción " + (i + 1));
                }
            }
        }

        List<String> excedidos = new ArrayList<>();
        validarLongitud("Nombre de Pregunta", nombre, MAX_NOMBRE_ALTA, excedidos);
        validarLongitud("Pregunta / enunciado", enunciado, MAX_ENUNCIADO_ALTA, excedidos);
        validarLongitud("Descripción", descripcion, MAX_DESCRIPCION_ALTA, excedidos);

        List<String> errores = new ArrayList<>();
        if (!omisiones.isEmpty()) errores.add("Faltan datos obligatorios: " + String.join(", ", omisiones));
        if (!excedidos.isEmpty()) errores.add("Campos excedidos: " + String.join(", ", excedidos));
        if (!errores.isEmpty()) throw new IllegalArgumentException(String.join("\n", errores));
    }

    private void validarOpcionesAlta(List<OpcionRespuesta> opciones) {
        if (opciones.size() < GestorOpcionesRespuesta.MINIMO_OPCIONES) {
            throw new IllegalArgumentException("La pregunta debe tener al menos dos opciones de respuesta.");
        }
        Set<Long> ids = new LinkedHashSet<>();
        Set<Integer> ordenes = new LinkedHashSet<>();
        BigDecimal suma = BigDecimal.ZERO;
        for (OpcionRespuesta opcion : opciones) {
            if (!Boolean.TRUE.equals(opcion.getActivo())) {
                throw new IllegalArgumentException("Las opciones de respuesta deben estar activas.");
            }
            if (!ids.add(opcion.getId()) || !ordenes.add(opcion.getOrden())) {
                throw new IllegalArgumentException("No se puede repetir una opción ni su orden.");
            }
            double puntaje = opcion.getPuntaje();
            if (!Double.isFinite(puntaje) || puntaje < 0) {
                throw new IllegalArgumentException("Las ponderaciones deben ser números finitos mayores o iguales a cero.");
            }
            suma = suma.add(BigDecimal.valueOf(puntaje));
        }
        if (suma.compareTo(BigDecimal.TEN) != 0) {
            throw new IllegalArgumentException("Las ponderaciones de las opciones deben sumar 10 puntos.");
        }
    }

    /** Modifica los datos editables definidos en CU022. */
    public void modificarPregunta(Pregunta pregunta, TipoPregunta tipoPregunta, String nombre,
                                  String enunciado, String descripcion,
                                  List<OpcionRespuesta> opciones) {
        validarPreguntaExistente(pregunta);
        validarTipoPregunta(tipoPregunta);
        validarDatosPregunta(nombre, enunciado, descripcion, opciones);
        validarOpciones(opciones);

        Set<String> camposDuplicados = camposDuplicados(pregunta.getCompetencia(), pregunta.getFactor(),
                pregunta.getId(), nombre, enunciado);
        if (!camposDuplicados.isEmpty()) {
            throw new IllegalArgumentException("Ya existe otra pregunta con el mismo "
                    + String.join(" y ", camposDuplicados) + " para la competencia y el factor.");
        }

        boolean nuevaVersion = GestorOpcionesRespuesta.requiereNuevaVersion(pregunta.getOpciones(), opciones);
        preguntaDAO.modificarPregunta(pregunta, tipoPregunta, nombre.trim().toUpperCase(Locale.ROOT),
                enunciado.trim().toUpperCase(Locale.ROOT),
                descripcion == null ? "" : descripcion.trim().toUpperCase(Locale.ROOT), opciones, nuevaVersion);
    }

    /** Baja lógica según CU023 y el atributo activo de Pregunta. */
    public void darDeBajaPregunta(Pregunta pregunta) {
        validarPreguntaExistente(pregunta);
        if (servicioAuditoria == null || usuarioActual == null || usuarioActual.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Para dar de baja una pregunta debe configurarse ServicioAuditoria y el usuario actual.");
        }
        String entidad = "Pregunta " + pregunta.getNombre() + " (id " + pregunta.getId() + ")";
        preguntaDAO.eliminarPregunta(pregunta.getId(),
                () -> servicioAuditoria.registrarAuditoria("Baja lógica de pregunta", entidad, usuarioActual));
        pregunta.setActivo(false);
    }

    public void generarPreguntaIA(Competencia competencia, Factor factor) {
        validarCompetenciaYFactor(competencia, factor);
        // TODO: el diagrama marca este método como void, aunque CU021 necesita
        // devolver datos a la UI. Falta acordar el retorno y conectar IProveedorIA.
        if (proveedorIA == null) {
            throw new UnsupportedOperationException("Pendiente configurar IProveedorIA.");
        }
        throw new UnsupportedOperationException("Pendiente definir y aplicar el resultado generado.");
    }

    private void validarCompetenciaYFactor(Competencia competencia, Factor factor) {
        if (competencia == null || factor == null) {
            throw new IllegalArgumentException("Debe seleccionar una competencia y un factor.");
        }
        if (competencia.getId() == null || factor.getId() == null) {
            throw new IllegalArgumentException("La competencia y el factor deben existir en el sistema.");
        }
        if (factor.getCompetencia() == null
                || !Objects.equals(factor.getCompetencia().getId(), competencia.getId())) {
            throw new IllegalArgumentException("El factor no pertenece a la competencia seleccionada.");
        }
        if (!Boolean.TRUE.equals(competencia.getActivo()) || !Boolean.TRUE.equals(factor.getActivo())) {
            throw new IllegalArgumentException("La competencia y el factor deben estar activos.");
        }
    }

    private void validarPreguntaExistente(Pregunta pregunta) {
        if (pregunta == null || pregunta.getId() == null || pregunta.getFactor() == null) {
            throw new IllegalArgumentException("Debe seleccionar una pregunta válida.");
        }
        if (!Boolean.TRUE.equals(pregunta.getActivo())) {
            throw new IllegalArgumentException("La pregunta seleccionada no está activa.");
        }
        Long factorEmitido = preguntaDAO.obtenerFactorEmitido(pregunta.getId());
        if (factorEmitido != null && !factorEmitido.equals(pregunta.getFactor().getId())) {
            throw new IllegalArgumentException("No se puede reasignar el factor de una pregunta ya emitida.");
        }
        boolean registrada = preguntaDAO.obtenerPreguntasPorFactor(pregunta.getFactor().getId()).stream()
                .anyMatch(registro -> Objects.equals(registro.getId(), pregunta.getId()));
        if (!registrada) {
            throw new IllegalArgumentException("La pregunta seleccionada no está registrada.");
        }
    }

    private void validarTipoPregunta(TipoPregunta tipoPregunta) {
        if (tipoPregunta == null) {
            throw new IllegalArgumentException("Debe seleccionar un tipo de pregunta.");
        }
    }

    private void validarDatosPregunta(String nombre, String enunciado, String descripcion,
                                      List<OpcionRespuesta> opciones) {
        List<String> omisiones = new ArrayList<>();
        if (nombre == null || nombre.trim().isEmpty()) {
            omisiones.add("Nombre de Pregunta");
        }
        if (enunciado == null || enunciado.trim().isEmpty()) {
            omisiones.add("Pregunta / enunciado");
        }
        if (opciones == null || opciones.isEmpty()) {
            omisiones.add("Opción de Respuesta");
        }
        if (!omisiones.isEmpty()) {
            throw new IllegalArgumentException("Faltan datos obligatorios: " + String.join(", ", omisiones));
        }

        List<String> excedidos = new ArrayList<>();
        validarLongitud("Nombre de Pregunta", nombre, MAX_NOMBRE_PREGUNTA, excedidos);
        validarLongitud("Pregunta / enunciado", enunciado, MAX_ENUNCIADO, excedidos);
        if (descripcion != null) {
            validarLongitud("Descripción", descripcion, MAX_DESCRIPCION, excedidos);
        }
        if (!excedidos.isEmpty()) {
            throw new IllegalArgumentException("Campos excedidos: " + String.join(", ", excedidos));
        }
    }

    private void validarLongitud(String campo, String valor, int maximo, List<String> excedidos) {
        String recortado = valor.trim();
        int longitud = recortado.codePointCount(0, recortado.length());
        if (longitud > maximo) {
            excedidos.add(campo + " (máximo " + maximo + " caracteres)");
        }
    }

    private void validarOpciones(List<OpcionRespuesta> opciones) {
        if (opciones == null || opciones.isEmpty()) {
            throw new IllegalArgumentException("La pregunta debe tener al menos una opción de respuesta.");
        }
        if (opciones.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("La lista no puede contener opciones nulas.");
        }
        double suma = 0.0;
        for (OpcionRespuesta opcion : opciones) {
            if (opcion.getId() == null || !Boolean.TRUE.equals(opcion.getActivo())) {
                throw new IllegalArgumentException("Las opciones deben estar cargadas y activas en el sistema.");
            }
            if (opcion.getPuntaje() == null || opcion.getPuntaje() < 0.0) {
                throw new IllegalArgumentException("Las ponderaciones deben ser cero o positivas.");
            }
            suma += opcion.getPuntaje();
        }
        if (Math.abs(suma - 10.0) > 0.000001) {
            throw new IllegalArgumentException("Las ponderaciones de las opciones deben sumar 10 puntos.");
        }
    }

    private String normalizar(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
    }

    private Set<String> camposDuplicados(Competencia competencia, Factor factor, Long idExcluido,
                                         String nombre, String enunciado) {
        String nombreNormalizado = normalizar(nombre);
        String enunciadoNormalizado = normalizar(enunciado);
        Set<String> resultado = new LinkedHashSet<>();
        for (Pregunta existente : preguntaDAO.obtenerPreguntasPorFactor(factor.getId())) {
            if (!Boolean.TRUE.equals(existente.getActivo())
                    || Objects.equals(existente.getId(), idExcluido)
                    || existente.getCompetencia() == null
                    || !Objects.equals(existente.getCompetencia().getId(), competencia.getId())) {
                continue;
            }
            if (normalizar(existente.getNombre()).equals(nombreNormalizado)) {
                resultado.add("nombre");
            }
            if (normalizar(existente.getEnunciado()).equals(enunciadoNormalizado)) {
                resultado.add("enunciado");
            }
        }
        return resultado;
    }

}

