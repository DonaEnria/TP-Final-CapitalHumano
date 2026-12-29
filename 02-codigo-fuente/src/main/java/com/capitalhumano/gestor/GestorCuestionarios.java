package com.capitalhumano.gestor;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import com.capitalhumano.servicio.*;
import com.capitalhumano.persistencia.*;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Orquesta la generación de claves, la creación de evaluaciones y la exportación de CU025. */
public class GestorCuestionarios {
    private static final DateTimeFormatter FORMATO_ARCHIVO = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm");
    // La configuración actual no define cantidades de preguntas; se usan valores de implementación pendientes.
    private static final int PREGUNTAS_POR_FACTOR_POR_DEFECTO = 2;
    private static final int PREGUNTAS_POR_BLOQUE_POR_DEFECTO = 2;

    private static final String LETRAS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String DIGITOS = "0123456789";
    private static final String ALFANUMERICO = LETRAS + DIGITOS;
    private static final int LONGITUD_CLAVE = 8;

    private final CandidatoDAO candidatoDAO;
    private final CuestionarioDAO cuestionarioDAO;
    private final EvaluacionDAO evaluacionDAO;
    private final ExportadorExcel exportadorExcel;
    private final SecureRandom random = new SecureRandom();
    // Solo las claves pendientes de confirmación en la pantalla de CU025.
    private final Map<Integer, String> clavesPorCandidato = new HashMap<>();
    private ConfiguracionDAO configuracionDAO;
    private FactorDAO factorDAO;
    private PreguntaDAO preguntaDAO;
    private ServicioAuditoria auditoria;

    public GestorCuestionarios(CandidatoDAO candidatoDAO, CuestionarioDAO cuestionarioDAO,
                              EvaluacionDAO evaluacionDAO, ExportadorExcel exportadorExcel) {
        if (candidatoDAO == null || cuestionarioDAO == null || evaluacionDAO == null || exportadorExcel == null) {
            throw new IllegalArgumentException("Se requieren los DAO y ExportadorExcel de CU025.");
        }
        this.candidatoDAO = candidatoDAO;
        this.cuestionarioDAO = cuestionarioDAO;
        this.evaluacionDAO = evaluacionDAO;
        this.exportadorExcel = exportadorExcel;
    }

    /** Constructor de ejecución CU026; el constructor previo se conserva para no alterar CU025. */
    public GestorCuestionarios(CandidatoDAO candidatoDAO, CuestionarioDAO cuestionarioDAO,
                              EvaluacionDAO evaluacionDAO, ExportadorExcel exportadorExcel,
                              ConfiguracionDAO configuracionDAO, FactorDAO factorDAO,
                              PreguntaDAO preguntaDAO) {
        this(candidatoDAO, cuestionarioDAO, evaluacionDAO, exportadorExcel,
                configuracionDAO, factorDAO, preguntaDAO, null);
    }

    public GestorCuestionarios(CandidatoDAO candidatoDAO, CuestionarioDAO cuestionarioDAO,
                              EvaluacionDAO evaluacionDAO, ExportadorExcel exportadorExcel,
                              ConfiguracionDAO configuracionDAO, FactorDAO factorDAO,
                              PreguntaDAO preguntaDAO, ServicioAuditoria servicioAuditoria) {
        this(candidatoDAO, cuestionarioDAO, evaluacionDAO, exportadorExcel);
        if (configuracionDAO == null || factorDAO == null || preguntaDAO == null) {
            throw new IllegalArgumentException("CU026 requiere ConfiguracionDAO, FactorDAO y PreguntaDAO.");
        }
        this.configuracionDAO = configuracionDAO;
        this.factorDAO = factorDAO;
        this.preguntaDAO = preguntaDAO;
        this.auditoria = servicioAuditoria;
    }

    /** Descarta las claves temporales generadas en CU025 al cancelar o volver atrás. */
    public void limpiarClavesPendientes() {
        clavesPorCandidato.clear();
    }

    /** Genera una clave alfanumérica por candidato y devuelve DTO para mostrarla en CU025. */
    public List<CandidatoDTO> generarClavesAccesos(List<Candidato> candidatos) {
        validarSeleccion(candidatos);
        List<Candidato> activos = candidatoDAO.buscarActivos(candidatos);
        if (activos.size() != candidatos.size()) {
            throw new IllegalArgumentException("Todos los candidatos deben estar activos y registrados.");
        }
        clavesPorCandidato.clear();
        List<CandidatoDTO> resultado = new ArrayList<>();
        for (Candidato canonico : activos) {
            String clave = crearClave();
            clavesPorCandidato.put(canonico.getNroCandidato(), clave);
            resultado.add(new CandidatoDTO(canonico, clave));
        }
        return resultado;
    }

    /** Adaptador para la pantalla JavaFX de confirmación del CU025. */
    public List<CandidatoDTO> generarClavesAcceso(Collection<CandidatoDTO> seleccion) {
        if (seleccion == null || seleccion.isEmpty()) {
            throw new IllegalArgumentException("Debe seleccionar al menos un candidato.");
        }
        List<Candidato> candidatos = new ArrayList<>();
        for (CandidatoDTO dto : seleccion) {
            if (dto == null || dto.getNroCandidato() == null) {
                throw new IllegalArgumentException("La selección contiene un candidato inválido.");
            }
            List<Candidato> encontrados = candidatoDAO.buscarCandidatos(null, null, dto.getNroCandidato());
            if (encontrados.size() != 1) {
                throw new IllegalArgumentException("El candidato ya no está disponible.");
            }
            candidatos.add(encontrados.get(0));
        }
        return generarClavesAccesos(candidatos);
    }

    /** Crea la evaluación usando las claves generadas previamente para los candidatos. */
    public void evaluarCandidatos(List<Candidato> candidatos, Puesto puesto) {
        validarSeleccion(candidatos);
        if (puesto == null || !Boolean.TRUE.equals(puesto.getActivo())) {
            throw new IllegalArgumentException("Debe seleccionar un puesto activo.");
        }
        List<Candidato> activos = candidatoDAO.buscarActivos(candidatos);
        if (activos.size() != candidatos.size()) {
            throw new IllegalArgumentException("Todos los candidatos deben estar activos y registrados.");
        }
        Set<String> claves = new HashSet<>();
        for (Candidato candidato : activos) {
            String clave = clavesPorCandidato.get(candidato.getNroCandidato());
            if (clave == null) throw new IllegalStateException("Genere las claves antes de confirmar la evaluación.");
            if (!claves.add(clave.toUpperCase(Locale.ROOT)) || cuestionarioDAO.existeClave(clave)) {
                throw new IllegalStateException("Las claves de acceso deben ser únicas.");
            }

            if (tieneCuestionarioActivo(candidato)) {
                throw new IllegalStateException("Hay candidatos con cuestionarios activos o en curso.");
            }
        }

        Evaluacion evaluacion = new Evaluacion(null, new java.util.Date(), puesto);
        evaluacionDAO.guardarConCuestionarios(evaluacion, () -> {
            for (Candidato candidato : activos) {
                String clave = clavesPorCandidato.get(candidato.getNroCandidato());
                guardarCuestionario(new Cuestionario(EstadoCuestionario.ACTIVO, clave, candidato, evaluacion));
            }
        });
        activos.forEach(c -> clavesPorCandidato.remove(c.getNroCandidato()));
    }

    public boolean tieneCuestionarioActivo(Candidato candidato) {
        var q = cuestionarioDAO.obtenerCuestionarioActivo(candidato.getTipoDocumento(), candidato.getNroDocumento());
        if (q == null) return false;
        revisarVigencia(q);
        var estado = q.getEstado();
        return estado == EstadoCuestionario.ACTIVO || estado == EstadoCuestionario.EN_CURSO;
    }

    public void revisarVigencia(Cuestionario q) {
        if (configuracionDAO != null) marcarVencidoSiCorresponde(q);
    }

    protected void guardarCuestionario(Cuestionario cuestionario) {
        // CU025 congela las preguntas y versiones antes de entregar la clave.
        if (factorDAO == null) cuestionarioDAO.guardar(cuestionario);
        else cuestionarioDAO.guardar(cuestionario, prepararBloques(cuestionario));
    }

    /** Adapta el contrato de confirmación del frontend al flujo de evaluación usando CandidatoDTO. */
    public void evaluarCandidatos(Collection<CandidatoDTO> seleccion, Puesto puesto) {
        if (seleccion == null || seleccion.isEmpty()) {
            throw new IllegalArgumentException("Debe seleccionar al menos un candidato.");
        }
        List<Candidato> candidatos = new ArrayList<>();
        for (CandidatoDTO dto : seleccion) {
            if (dto == null || dto.getNroCandidato() == null || dto.getClaveAcceso() == null) {
                throw new IllegalArgumentException("La selección contiene un candidato o clave inválidos.");
            }
            String claveGenerada = clavesPorCandidato.get(dto.getNroCandidato());
            if (claveGenerada == null || !dto.getClaveAcceso().equals(claveGenerada)) {
                throw new IllegalStateException("La clave no corresponde a la selección generada en esta sesión.");
            }
            List<Candidato> encontrados = candidatoDAO.buscarCandidatos(null, null, dto.getNroCandidato());
            if (encontrados.size() != 1) {
                throw new IllegalArgumentException("El candidato ya no está disponible.");
            }
            candidatos.add(encontrados.get(0));
        }
        evaluarCandidatos(candidatos, puesto);
    }

    /** Exporta las filas de resultado definidas en el diagrama de clases. */
    public void exportarResultados(Puesto puesto, List<ResultadoExportacionDTO> resultado,
                                   String carpetaDestino) {
        if (puesto == null || resultado == null || carpetaDestino == null || carpetaDestino.trim().isEmpty()) {
            throw new IllegalArgumentException("Puesto, resultado y carpeta de destino son obligatorios.");
        }
        String nombrePuesto = normalizarNombreArchivo(puesto.getNombre());
        String nombre = FORMATO_ARCHIVO.format(LocalDateTime.now()) + "-" + nombrePuesto + ".xls";
        java.nio.file.Path archivo = java.nio.file.Paths.get(carpetaDestino).toAbsolutePath().normalize().resolve(nombre);
        exportadorExcel.exportarDatos(resultado, archivo.toString());
    }

    /** Exportación de claves que usa la pantalla de confirmación del CU025. */
    public void exportarResultado(Puesto puesto, List<CandidatoDTO> resultado,
                                  String carpetaDestino) {
        if (puesto == null || resultado == null || carpetaDestino == null || carpetaDestino.trim().isEmpty()) {
            throw new IllegalArgumentException("Puesto, resultado y carpeta de destino son obligatorios.");
        }
        String nombrePuesto = normalizarNombreArchivo(puesto.getNombre());
        String nombre = FORMATO_ARCHIVO.format(LocalDateTime.now()) + "-" + nombrePuesto + ".xls";
        java.nio.file.Path archivo = java.nio.file.Paths.get(carpetaDestino)
                .toAbsolutePath().normalize().resolve(nombre);
        exportadorExcel.exportarDatos(resultado, archivo.toString());
    }

    /** Obtiene los parámetros vinculados al cuestionario ya emitido. */
    public ConfiguracionSistema obtenerParametros(Cuestionario cuestionario) {
        requerirDependenciasCU026();
        if (cuestionario == null || cuestionario.getId() == null) {
            throw new IllegalArgumentException("Debe indicar un cuestionario registrado.");
        }
        return configuracionDAO.obtenerParametrosParaCuestionario(cuestionario.getId());
    }

    public CuestionarioDAO.Emision cargarPorClave(String clave) {
        if (clave == null || clave.isBlank()) throw new IllegalArgumentException("La clave es obligatoria.");
        var emision = cuestionarioDAO.cargarPorClave(clave.trim());
        validarEmision(emision.items(), emision.cuestionario().getCantidadPreguntasPorBloque());
        return emision;
    }

    public Cuestionario porClave(String clave) {
        return cargarPorClave(clave).cuestionario();
    }

    private Cuestionario identificar(String tipoDoc, String nroDoc, String clave) {
        requerirDependenciasCU026();
        if (tipoDoc == null || tipoDoc.isBlank() || nroDoc == null || nroDoc.isBlank())
            throw new IllegalArgumentException("Tipo y número de documento son obligatorios.");
        var q = porClave(clave);
        var candidato = q.getCandidato();
        if (!tipoDoc.trim().equalsIgnoreCase(candidato.getTipoDocumento())
                || !nroDoc.trim().equals(candidato.getNroDocumento()))
            throw new IllegalArgumentException("La clave no corresponde al candidato.");
        verificarAcceso(q);
        return q;
    }

    /** Consultar las instrucciones no consume un ingreso. */
    public Cuestionario validarIngreso(String tipoDoc, String nroDoc, String clave) {
        var q = identificar(tipoDoc, nroDoc, clave);
        if (!abierto(q)) throw new IllegalArgumentException("El cuestionario se encuentra "
                + q.getEstado().name().replace('_', ' ') + ".");
        return q;
    }

    private boolean abierto(Cuestionario q) {
        return q.getEstado() == EstadoCuestionario.ACTIVO || q.getEstado() == EstadoCuestionario.EN_CURSO;
    }

    private void verificarAcceso(Cuestionario q) {
        if (!abierto(q) || marcarVencidoSiCorresponde(q)) return;
        if (q.getCantidadAccesos() >= obtenerParametros(q).getCantidadAccesosMaximos())
            avanzar(q, EstadoCuestionario.INCOMPLETO, q.getPosicion(), false, null);
    }

    public Cuestionario iniciarCuestionario(String tipoDoc, String nroDoc, String clave) {
        var q = identificar(tipoDoc, nroDoc, clave);
        if (abierto(q)) {
            // Las emisiones anteriores sin bloques se preparan al pedir el primero.
            var estado = q.getBloques().isEmpty() ? q.getEstado() : EstadoCuestionario.EN_CURSO;
            avanzar(q, estado, q.getPosicion(), true, null);
        }
        return q;
    }

    /**
     * Devuelve el primer bloque pendiente. En el primer ingreso, esta llamada ocurre
     * solamente después de que la interfaz recibió la aceptación de las instrucciones.
     */
    public BloqueCuestionario obtenerBloquePendiente(Cuestionario cuestionario) {
        requerirDependenciasCU026();
        validarCuestionarioPersistido(cuestionario);
        if (marcarVencidoSiCorresponde(cuestionario)) return null;
        if (cuestionario.getEstado() != EstadoCuestionario.ACTIVO
                && cuestionario.getEstado() != EstadoCuestionario.EN_CURSO) {
            return null;
        }
        if (cuestionario.getEstado() == EstadoCuestionario.ACTIVO && cuestionario.getBloques().isEmpty()) {
            var items = prepararBloques(cuestionario);
            cuestionario.iniciar();
            cuestionario.cambiarEstado(EstadoCuestionario.EN_CURSO);
            cuestionarioDAO.iniciarConBloques(cuestionario, items);
        }
        for (BloqueCuestionario bloque : cuestionario.getBloques()) {
            if (!Boolean.TRUE.equals(bloque.getCompletado())) return bloque;
        }
        return null;
    }

    /** Guarda la elección antes de reflejarla en la pantalla, incluso si se sale a mitad de bloque. */
    public void responder(Cuestionario q, int indice, OpcionRespuesta opcion) {
        var bloque = obtenerBloquePendiente(q);
        int local = indice - q.getPosicion();
        if (bloque == null || q.getEstado() != EstadoCuestionario.EN_CURSO
                || local < 0 || local >= bloque.getPreguntas().size())
            throw new IllegalStateException("Este bloque ya no admite respuestas.");
        var pregunta = bloque.getPreguntas().get(local);
        // Una relectura JDBC puede devolver otra instancia de la misma opción.
        if (opcion == null || opcion.getId() == null)
            throw new IllegalArgumentException("Seleccione una opción emitida.");
        var emitida = pregunta.getOpciones().stream()
                .filter(o -> opcion.getId().equals(o.getId())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("La opción no pertenece a la pregunta emitida."));
        var respuesta = new RespuestaCandidato(pregunta, emitida);
        cuestionarioDAO.guardarRespuesta(q, indice, respuesta);
        bloque.registrarSeleccion(respuesta);
    }

    /** Confirma el bloque y, si es el último, los resultados en la misma transacción. */
    public void confirmarBloque(Cuestionario q) {
        var bloque = obtenerBloquePendiente(q);
        if (bloque == null || q.getEstado() != EstadoCuestionario.EN_CURSO)
            throw new IllegalStateException("No hay bloques pendientes para este cuestionario.");
        var omitidas = new ArrayList<String>();
        for (int i = 0; i < bloque.getPreguntas().size(); i++) {
            var pregunta = bloque.getPreguntas().get(i);
            if (bloque.getRespuestas().stream().noneMatch(r -> r.getPregunta().equals(pregunta)))
                omitidas.add(String.valueOf(q.getPosicion() + i + 1));
        }
        if (!omitidas.isEmpty()) throw new IllegalArgumentException("Falta responder: " + String.join(", ", omitidas));
        int siguiente = q.getPosicion() + bloque.getPreguntas().size();
        if (bloque != q.getBloques().getLast()) {
            avanzar(q, EstadoCuestionario.EN_CURSO, siguiente, false, null);
            return;
        }
        var respuestas = cuestionarioDAO.porClave(q.getClave()).getBloques().stream()
                .flatMap(b -> b.getRespuestas().stream()).toList();
        if (respuestas.size() != siguiente) throw new IllegalStateException("Hay respuestas pendientes de guardar.");
        avanzar(q, EstadoCuestionario.COMPLETADO, siguiente, false, calcularResultados(q, respuestas));
    }

    private void avanzar(Cuestionario q, EstadoCuestionario nuevo, int siguiente, boolean ingreso,
                         ResultadoCuestionario resultado) {
        var anterior = q.getEstado();
        var avance = registrarAvance(q, anterior, q.ultimoIngreso(), q.getPosicion(), siguiente, nuevo, ingreso);
        var guardados = cuestionarioDAO.guardarAvance(q, avance, resultado, () -> {
            if (auditoria != null)
                auditoria.registrarEjecucion(q.getId(), avance.instante(), avance.accion(), avance.estado().name());
        });
        q.restaurarEjecucion(avance.estado(), avance.inicio(), avance.fin(), avance.fechaCambio(), avance.accesos());
        q.restaurarProgreso(avance.ultimoIngreso(), avance.posicion());
        if (avance.bloque() != null)
            q.getBloques().get(avance.bloque() - 1).registrarConfirmacion(avance.instante());
        guardados.forEach(q::agregarResultado);
    }

    /** Registra respuestas solo cuando están completas y actualiza el cuestionario asociado. */
    public void guardarBloqueCuestionario(BloqueCuestionario bloque) {
        if (bloque == null || bloque.getCuestionario() == null) {
            throw new IllegalArgumentException("El bloque debe pertenecer a un cuestionario.");
        }
        Cuestionario cuestionario = bloque.getCuestionario();
        requerirDependenciasCU026();
        validarCuestionarioPersistido(cuestionario);
        if (marcarVencidoSiCorresponde(cuestionario)) return;
        if (!Boolean.TRUE.equals(bloque.validarRespuestasCompletas())) return;
        if (cuestionario.getEstado() != EstadoCuestionario.EN_CURSO) {
            throw new IllegalStateException("Solo se pueden guardar bloques de un cuestionario EN_CURSO.");
        }
        var fecha = new Date();
        cuestionarioDAO.guardarBloque(bloque, fecha);
        bloque.registrarConfirmacion(fecha);
    }

    /** Calcula los resultados del puesto y completa el cuestionario. */
    public void finalizarCuestionario(Cuestionario cuestionario) {
        requerirDependenciasCU026();
        validarCuestionarioPersistido(cuestionario);
        if (marcarVencidoSiCorresponde(cuestionario)) return;
        if (cuestionario.getEstado() == EstadoCuestionario.COMPLETADO) return;
        if (cuestionario.getEstado() != EstadoCuestionario.EN_CURSO
                || cuestionario.getBloques().isEmpty()
                || cuestionario.getBloques().stream().anyMatch(b -> !Boolean.TRUE.equals(b.getCompletado()))) {
            throw new IllegalStateException("El cuestionario solo finaliza cuando todos sus bloques están completos.");
        }
        var respuestas = cuestionario.getBloques().stream().flatMap(b -> b.getRespuestas().stream()).toList();
        var resumen = calcularResultados(cuestionario, respuestas);
        var avance = registrarAvance(cuestionario, cuestionario.getEstado(), cuestionario.ultimoIngreso(),
                cuestionario.getPosicion(), cuestionario.getPosicion(), EstadoCuestionario.COMPLETADO, false);
        var guardados = cuestionarioDAO.finalizar(cuestionario, avance, resumen);
        cuestionario.restaurarEjecucion(avance.estado(), avance.inicio(), avance.fin(), avance.fechaCambio(), avance.accesos());
        guardados.forEach(cuestionario::agregarResultado);
    }

    /** Cierra los cuestionarios vencidos cuando la tarea programada invoca esta operación. */
    public void finalizarCuestionariosVencidos() {
        requerirDependenciasCU026();
        cuestionarioDAO.abiertos().forEach(this::revisarVigencia);
    }

    private List<CuestionarioDAO.ItemEmision> prepararBloques(Cuestionario cuestionario) {
        int preguntasPorFactor = cuestionario.getCantidadPreguntasPorFactor() == null
                ? PREGUNTAS_POR_FACTOR_POR_DEFECTO : cuestionario.getCantidadPreguntasPorFactor();
        int preguntasPorBloque = cuestionario.getCantidadPreguntasPorBloque() == null
                ? PREGUNTAS_POR_BLOQUE_POR_DEFECTO : cuestionario.getCantidadPreguntasPorBloque();
        if (preguntasPorFactor <= 0 || preguntasPorBloque <= 0) {
            throw new IllegalStateException("Las cantidades de preguntas por factor y por bloque deben ser positivas.");
        }
        cuestionario.setCantidadPreguntasPorFactor(preguntasPorFactor);
        cuestionario.setCantidadPreguntasPorBloque(preguntasPorBloque);

        Puesto puesto = cuestionario.getPuesto();
        if (puesto == null || puesto.getCompetenciasRequeridas().isEmpty()) {
            throw new IllegalStateException("El cuestionario no tiene competencias requeridas asociadas al puesto.");
        }
        List<Pregunta> seleccionadas = new ArrayList<>();
        for (CompetenciaRequerida requerida : puesto.getCompetenciasRequeridas()) {
            Competencia competencia = requerida.getCompetencia();
            if (competencia == null || competencia.getId() == null || !Boolean.TRUE.equals(competencia.getActivo()))
                throw new IllegalStateException("El puesto contiene una competencia inválida o inactiva.");
            int anteriores = seleccionadas.size();
            for (Factor factor : factorDAO.obtenerFactoresPorCompetencia(competencia.getId())) {
                if (!Boolean.TRUE.equals(factor.getActivo())) continue;
                List<Pregunta> disponibles = new ArrayList<>();
                for (Pregunta pregunta : preguntaDAO.obtenerPreguntasPorFactor(factor.getId())) {
                    if (Boolean.TRUE.equals(pregunta.getActivo())) disponibles.add(pregunta);
                }
                if (disponibles.size() < Math.max(2, preguntasPorFactor)) continue;
                Collections.shuffle(disponibles, random);
                seleccionadas.addAll(disponibles.subList(0, preguntasPorFactor));
            }
            if (seleccionadas.size() == anteriores)
                throw new IllegalStateException("La competencia " + competencia.getNombre()
                        + " no posee factores con preguntas suficientes.");
        }
        if (seleccionadas.isEmpty()) {
            throw new IllegalStateException("No hay factores activos con preguntas suficientes para iniciar el cuestionario.");
        }
        Collections.shuffle(seleccionadas, random);
        return prepararItems(seleccionadas, preguntasPorBloque);
    }

    protected List<CuestionarioDAO.ItemEmision> prepararItems(List<Pregunta> seleccion, int tam) {
        var items = new ArrayList<CuestionarioDAO.ItemEmision>();
        for (var pregunta : seleccion) {
            // La emisión conserva la versión que se usará al recuperar las respuestas del candidato.
            var versiones = cuestionarioDAO.versionesOpcionesActivas(pregunta.getId());
            if (versiones.size() != 1)
                throw new IllegalStateException("La pregunta debe tener una única versión de opciones activa.");
            int orden = items.size();
            items.add(new CuestionarioDAO.ItemEmision(pregunta.getId(), pregunta.getFactor(), pregunta.getEnunciado(),
                    pregunta.getOpciones(), versiones.getFirst(), orden / tam + 1, orden, orden % tam + 1));
        }
        validarEmision(items, tam);
        return List.copyOf(items);
    }

    protected void validarEmision(List<CuestionarioDAO.ItemEmision> items, int tam) {
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            if (item.ordenGlobal() != i)
                throw new IllegalStateException("El orden global debe ser consecutivo y comenzar en cero.");
            validarPreguntaIncluida(item.numeroBloque(), tam, item.ordenGlobal(), item.ordenEnBloque(),
                    item.versionOpciones(), item.opciones());
        }
    }

    /** El orden global comienza en cero. El bloque y su orden interno comienzan en uno. */
    protected static void validarPreguntaIncluida(int numero, int tam, int ordenGlobal, int ordenEnBloque,
                                                  int version, List<OpcionRespuesta> opciones) {
        if (numero < 1 || tam < 1 || ordenEnBloque < 1 || ordenEnBloque > tam
                || ordenGlobal != (numero - 1) * tam + ordenEnBloque - 1) {
            throw new IllegalStateException("El orden de la pregunta no corresponde al bloque.");
        }
        if (version < 1 || opciones.isEmpty()) {
            throw new IllegalStateException("La versión de opciones no existe para esta pregunta.");
        }
    }

    protected Avance registrarAvance(Cuestionario q, EstadoCuestionario anterior, Date ultimoIngreso,
                                     int posicion, int siguiente, EstadoCuestionario nuevo, boolean ingreso) {
        Date ahora = new Date();
        boolean confirma = siguiente > posicion;
        Integer bloque = confirma ? posicion / q.getCantidadPreguntasPorBloque() + 1 : null;
        Date inicio = ingreso && q.getFechaInicio() == null ? ahora : q.getFechaInicio();
        Date fin = nuevo == EstadoCuestionario.COMPLETADO ? ahora : q.getFechaFin();
        return new Avance(nuevo, inicio, fin, ingreso ? ahora : ultimoIngreso,
                q.getCantidadAccesos() + (ingreso ? 1 : 0), siguiente,
                anterior == nuevo ? q.getFechaCambioEstado() : ahora, ahora, bloque,
                confirma ? "Confirmar bloque" : ingreso ? "Ingresar" : "Cambiar estado");
    }

    /** CU026 y la reconstrucción histórica aplican el mismo cálculo a las opciones elegidas. */
    protected ResultadoCuestionario calcularResultados(Cuestionario cuestionario,
                                                         List<RespuestaCandidato> respuestas) {
        Puesto puesto = cuestionario.getPuesto();
        List<Resultado> resultados = new ArrayList<>();
        Set<Long> aprobadas = new HashSet<>();
        // Preguntas distintas pueden representar el mismo factor con instancias Java diferentes.
        Map<Long, List<RespuestaCandidato>> respuestasPorFactor = new LinkedHashMap<>();
        for (RespuestaCandidato respuesta : respuestas) {
            Factor factor = respuesta.getPregunta().getFactor();
            respuestasPorFactor.computeIfAbsent(factor.getId(), ignorado -> new ArrayList<>()).add(respuesta);
        }
        for (CompetenciaRequerida requerida : puesto.getCompetenciasRequeridas()) {
            Resultado resultado = new Resultado(requerida);
            for (List<RespuestaCandidato> grupo : respuestasPorFactor.values()) {
                Factor factor = grupo.get(0).getPregunta().getFactor();
                if (factor.getCompetencia() != null
                        && Objects.equals(factor.getCompetencia().getId(), requerida.getCompetencia().getId())) {
                    ResultadoFactor resultadoFactor = new ResultadoFactor(factor, grupo);
                    resultadoFactor.calcularPuntajeFactor();
                    resultado.agregarResultadoFactor(resultadoFactor);
                }
            }
            resultado.calcularPuntaje();
            if (resultado.cumpleMinimo()) aprobadas.add(requerida.getCompetencia().getId());
            resultados.add(resultado);
        }
        return new ResultadoCuestionario(List.copyOf(resultados),
                resultados.stream().mapToDouble(Resultado::getPuntajeObtenido).average().orElse(0),
                resultados.stream().mapToDouble(Resultado::getPuntajeRequerido).average().orElse(0),
                Set.copyOf(aprobadas));
    }

    private void validarCuestionarioPersistido(Cuestionario cuestionario) {
        if (cuestionario == null || cuestionario.getId() == null
                || !cuestionarioDAO.existe(cuestionario.getId())) {
            throw new IllegalArgumentException("El cuestionario debe estar guardado antes de ejecutar CU026.");
        }
    }

    private void requerirDependenciasCU026() {
        if (configuracionDAO == null || factorDAO == null || preguntaDAO == null) {
            throw new IllegalStateException("CU026 requiere crear GestorCuestionarios con sus DAO de ejecución.");
        }
    }

    private boolean marcarVencidoSiCorresponde(Cuestionario q) {
        if (!abierto(q)) return false;
        boolean enCurso = q.getEstado() == EstadoCuestionario.EN_CURSO;
        // Para las emisiones de CU025 se mantiene la vigencia previa de 15 días sin iniciar.
        boolean vencido = !enCurso && cuestionarioDAO.tieneBloques(q.getId())
                ? q.getFechaCreacion().toInstant().plus(java.time.Duration.ofDays(15)).isBefore(java.time.Instant.now())
                : q.validarTiempoMaximo(obtenerParametros(q).getTiempoMaximoMinutos());
        if (!vencido) return false;
        avanzar(q, enCurso ? EstadoCuestionario.INCOMPLETO : EstadoCuestionario.SIN_CONTESTAR,
                q.getPosicion(), false, null);
        return true;
    }

    private void validarSeleccion(List<Candidato> candidatos) {
        if (candidatos == null || candidatos.isEmpty()) throw new IllegalArgumentException("Debe seleccionar al menos un candidato.");
        Set<Integer> numeros = new HashSet<>();
        for (Candidato candidato : candidatos) {
            if (candidato == null || candidato.getNroCandidato() == null) throw new IllegalArgumentException("La lista contiene un candidato inválido.");
            if (!numeros.add(candidato.getNroCandidato())) throw new IllegalArgumentException("La selección contiene candidatos duplicados.");
        }
    }

    private String crearClave() {
        String clave;
        do {
            List<Character> chars = new ArrayList<>(LONGITUD_CLAVE);
            chars.add(LETRAS.charAt(random.nextInt(LETRAS.length())));
            chars.add(DIGITOS.charAt(random.nextInt(DIGITOS.length())));
            for (int i = 2; i < LONGITUD_CLAVE; i++) {
                chars.add(ALFANUMERICO.charAt(random.nextInt(ALFANUMERICO.length())));
            }
            Collections.shuffle(chars, random);
            StringBuilder sb = new StringBuilder(LONGITUD_CLAVE);
            chars.forEach(sb::append);
            clave = sb.toString();
        } while (clavePendiente(clave) || cuestionarioDAO.existeClave(clave));
        return clave;
    }

    private boolean clavePendiente(String clave) {
        return clavesPorCandidato.values().stream().anyMatch(c -> c.equalsIgnoreCase(clave));
    }

    private String normalizarNombreArchivo(String nombre) {
        String limpio = nombre == null ? "Puesto" : nombre.trim();
        limpio = Normalizer.normalize(limpio, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        limpio = limpio.replaceAll("[^A-Za-z0-9._ -]", "_").replaceAll("\\s+", "-");
        return limpio.isBlank() ? "Puesto" : limpio;
    }
}
