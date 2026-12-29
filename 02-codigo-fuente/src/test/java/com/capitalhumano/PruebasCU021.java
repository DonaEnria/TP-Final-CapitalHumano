package com.capitalhumano;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import com.capitalhumano.gestor.*;
import com.capitalhumano.persistencia.*;
import java.util.ArrayList;
import java.util.List;

/** Requiere CAPITAL_TEST_SCHEMA. Con --cu020-cu021 se ejecutan solo la búsqueda y el alta. */
public final class PruebasCU021 {
    private static BaseSQL base;
    private static CompetenciaDAO competenciaDAO;
    private static FactorDAO factorDAO;
    private static OpcionRespuestaDAO opcionDAO;
    private static int ejecutadas;
    private static int fallidas;

    private PruebasCU021() { }

    public static void main(String[] args) {
        boolean soloBusquedaYAlta = List.of(args).contains("--cu020-cu021");
        CatalogoPruebas.ejecutar(db -> ejecutarPruebas(db, soloBusquedaYAlta));
    }

    private static void ejecutarPruebas(BaseSQL db, boolean soloBusquedaYAlta) {
        ejecutadas = 0;
        fallidas = 0;
        base = db;
        competenciaDAO = new CompetenciaDAOSQL(db);
        factorDAO = new FactorDAOSQL(db, competenciaDAO);
        opcionDAO = new OpcionRespuestaDAOSQL(db);

        probar("búsqueda de opciones por texto, ignorando mayúsculas y ordenando", PruebasCU021::buscarOpciones);
        probar("búsqueda de opciones excluye inactivas", PruebasCU021::opcionesActivas);
        probar("búsqueda vacía de opciones devuelve todas las activas", PruebasCU021::opcionesSinFiltro);
        probar("el selector separa las preguntas y sus versiones", PruebasCU021::validarCatalogoOpciones);
        probar("el selector excluye conjuntos con una sola alternativa", PruebasCU021::conjuntoIncompleto);
        probar("alta desde opción múltiple y consulta por ID en CU020", () ->
                altaDesdeConjunto("COOPERACIÓN 1", TipoPregunta.OPCION_MULTIPLE, List.of(5.5, 3.5, 1.0)));
        probar("alta desde verdadero/falso permite ponderar con cero", () ->
                altaDesdeConjunto("COOPERACIÓN 2", TipoPregunta.VERDADERO_FALSO, List.of(0.0, 10.0)));
        probar("alta desde escala de cuatro opciones conserva los decimales", () ->
                altaDesdeConjunto("CLARIDAD 2", TipoPregunta.ESCALA, List.of(0.1, 0.2, 0.3, 9.4)));
        probar("alta usa el conjunto elegido aunque haya otro del mismo tipo", () ->
                altaDesdeConjunto("Escala", TipoPregunta.ESCALA, List.of(7.0, 2.0, 1.0)));
        probar("alta rechaza un origen inexistente", PruebasCU021::origenInexistente);
        probar("alta rechaza filas ajenas, incompletas o alteradas", PruebasCU021::grillaInvalida);
        probar("búsqueda de competencias lista solo activas", PruebasCU021::buscarCompetenciasActivas);
        probar("búsqueda de factores resuelve competencia y filtra activo/nombre", PruebasCU021::buscarFactores);
        probar("el selector lista en orden los factores activos de la competencia", PruebasCU021::factoresDelSelector);
        probar("CU020 busca solo por factor con texto literal y competencias activas", PruebasCU021::buscarSoloPorFactor);
        probar("búsqueda de factores requiere DAO de competencias", PruebasCU021::factorSinCompetenciaDAO);
        probar("alta correcta persiste, normaliza y conserva relaciones", PruebasCU021::altaCorrecta);
        probar("alta admite descripción opcional nula", PruebasCU021::descripcionOpcional);
        probar("alta acepta los límites máximos exactos de los tres campos", PruebasCU021::limitesMaximosAceptados);
        probar("alta cuenta caracteres Unicode tras normalizar", PruebasCU021::longitudNormalizada);
        probar("alta rechaza nombre mayor a 100 caracteres", PruebasCU021::nombreExcedido);
        probar("alta rechaza enunciado mayor a 500 caracteres", PruebasCU021::enunciadoExcedido);
        probar("alta rechaza descripción mayor a 1000 caracteres", PruebasCU021::descripcionExcedida);
        probar("alta informa todos los campos excedidos", PruebasCU021::informaTodosLosExcedidos);
        probar("alta detalla omisiones y excesos en la misma respuesta", PruebasCU021::omisionesYExcesos);
        probar("alta detecta nombre exacto duplicado sin distinguir mayúsculas", PruebasCU021::nombreDuplicado);
        probar("alta no toma coincidencias parciales como duplicados", PruebasCU021::nombreParcialNoEsDuplicado);
        probar("alta rechaza el mismo enunciado con otro nombre", PruebasCU021::enunciadoDuplicado);
        probar("alta identifica ambas coincidencias aunque provengan de preguntas distintas",
                PruebasCU021::ambosCamposDuplicados);
        probar("alta permite la misma pregunta en otro factor de la competencia", PruebasCU021::otroFactor);
        probar("alta rechaza nombre vacío", () -> errorEnAlta(null, "Enunciado", opcionesValidas(), TipoPregunta.ESCALA));
        probar("alta rechaza nombre en blanco", () -> errorEnAlta("   ", "Enunciado", opcionesValidas(), TipoPregunta.ESCALA));
        probar("alta rechaza enunciado vacío", () -> errorEnAlta("Nombre", "", opcionesValidas(), TipoPregunta.ESCALA));
        probar("alta rechaza lista de opciones vacía", () -> errorEnAlta("Nombre", "Enunciado", List.of(), TipoPregunta.ESCALA));
        probar("alta rechaza lista de opciones nula", () -> errorEnAlta("Nombre", "Enunciado", null, TipoPregunta.ESCALA));
        probar("alta rechaza tipo de pregunta nulo", () -> errorEnAlta("Nombre", "Enunciado", opcionesValidas(), null));
        probar("alta rechaza competencia inactiva", PruebasCU021::competenciaInactiva);
        probar("alta rechaza factor inactivo", PruebasCU021::factorInactivo);
        probar("alta rechaza factor que pertenece a otra competencia", PruebasCU021::factorDeOtraCompetencia);
        probar("alta rechaza competencia/factor sin id", PruebasCU021::elementosSinId);
        probar("alta rechaza opción nula", PruebasCU021::opcionNula);
        probar("alta rechaza opción sin id", PruebasCU021::opcionSinId);
        probar("alta rechaza opción inactiva", PruebasCU021::opcionInactiva);
        probar("alta rechaza puntaje nulo", PruebasCU021::puntajeNulo);
        probar("alta rechaza puntaje negativo", PruebasCU021::puntajeNegativo);
        probar("alta rechaza suma de puntajes distinta de 10", PruebasCU021::sumaIncorrecta);
        probar("alta requiere dos opciones con identificadores y órdenes distintos", PruebasCU021::opcionesInvalidas);
        probar("alta rechaza ponderaciones faltantes o no finitas de la grilla", PruebasCU021::puntajesInvalidos);
        probar("alta rechaza una suma apenas superior a 10 sin redondearla", PruebasCU021::sumaExcedida);
        probar("búsqueda CU020 sigue filtrando y devuelve preguntas activas", PruebasCU021::regresionBusquedaCU020);
        probar("CU020 combina filtros, busca por factor solo y conserva el orden", PruebasCU021::criteriosCU020);
        probar("CU020 trata los caracteres especiales como texto literal", PruebasCU021::textoLiteralCU020);
        probar("CU020 y CU021 excluyen preguntas, factores y competencias inactivos", PruebasCU021::catalogoInactivo);
        probar("cada consulta recupera las preguntas de la base y separa sus opciones", PruebasCU021::lecturaDesdeBase);
        probar("cada pregunta recupera su factor y competencia por clave", PruebasCU021::relacionesPorClave);
        if (!soloBusquedaYAlta) {
            probar("la baja oculta la pregunta y conserva sus opciones", PruebasCU021::bajaLogica);
            probar("modificación CU022 conserva id y valida duplicados", PruebasCU021::regresionModificacionCU022);
            probar("modificación CU022 también rechaza longitudes excedidas sin mutar la pregunta", PruebasCU021::regresionLongitudCU022);
            probar("CU025 requiere al menos un factor activo con dos preguntas activas", PruebasCU021::regresionEvaluabilidadCU025);
        }

        System.out.println("Pruebas ejecutadas: " + ejecutadas + "; fallidas: " + fallidas + ".");
        if (fallidas > 0) throw new AssertionError("Fallaron " + fallidas + " pruebas.");
    }

    private static void buscarOpciones() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> encontradas = f.gestorOpciones.buscarOpciones("  SÍ ");
        igual(2, encontradas.size());
        igual("Sí", encontradas.get(0).getTexto());
        igual("Sí, parcialmente", encontradas.get(1).getTexto());
    }

    private static void opcionesActivas() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> encontradas = f.gestorOpciones.buscarOpciones("inactiva");
        igual(0, encontradas.size());
    }

    private static void opcionesSinFiltro() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> encontradas = f.gestorOpciones.buscarOpciones(null);
        igual(21, encontradas.size()); // 18 de inicial.sql y tres del esquema de prueba
        igual(21L, encontradas.stream().map(OpcionRespuesta::getId).distinct().count());
    }

    private static void validarCatalogoOpciones() {
        var gestor = new GestorOpcionesRespuesta(opcionDAO);
        var conjuntos = gestor.buscarConjuntos();
        igual(7, conjuntos.size()); // Seis preguntas iniciales y la escala de CatalogoPruebas.
        igual(7L, conjuntos.stream().map(PreguntaDTO::getId).distinct().count());
        var prueba = conjuntos.stream().filter(p -> p.getNombre().equals("Escala")).findFirst().orElseThrow();
        var escala = gestor.opcionesParaAlta(prueba.getId());
        igual(List.of("Sí", "Sí, parcialmente", "No"), escala.stream().map(OpcionRespuesta::getTexto).toList());
        igual(List.of(5.0, 3.0, 2.0), escala.stream().map(OpcionRespuesta::getPuntaje).toList());
        var frecuencia = opcionDAO.obtenerOpcionesPorTipo(TipoPregunta.ESCALA);
        igual(List.of("Siempre", "Casi siempre", "A veces", "Nunca"),
                frecuencia.stream().map(OpcionRespuesta::getTexto).toList());
        var multiples = opcionDAO.obtenerOpcionesPorTipo(TipoPregunta.OPCION_MULTIPLE);
        igual(3, multiples.size());
        igual(List.of(1, 2, 3), multiples.stream().map(OpcionRespuesta::getOrden).toList());
        var binarias = opcionDAO.obtenerOpcionesPorTipo(TipoPregunta.VERDADERO_FALSO);
        igual(List.of("Verdadero", "Falso"), binarias.stream().map(OpcionRespuesta::getTexto).toList());
    }

    private static void conjuntoIncompleto() {
        Fixture f = new Fixture();
        // Simula un catálogo incompleto sin pasar por la validación del alta.
        var incompleta = new Pregunta(null, "INCOMPLETA", "Enunciado", "", true, TipoPregunta.ESCALA,
                f.competencia, f.factor, List.of(new OpcionRespuesta(null, "Única", 10.0, 1, true)));
        f.preguntaDAO.crearPregunta(incompleta);
        long id = incompleta.getId();
        igual(1, opcionDAO.obtenerOpcionesPorVersion(id, 1).size());
        igual(List.of(), f.gestorOpciones.opcionesParaGrilla(id));
        afirmar(f.gestorOpciones.buscarConjuntos().stream().noneMatch(p -> p.getId() == id),
                "El selector ofreció un conjunto incompleto.");
    }

    /** Recorre las mismas operaciones que usa PreguntasUI para seleccionar, guardar y volver a buscar. */
    private static void altaDesdeConjunto(String nombreOrigen, TipoPregunta tipo, List<Double> puntajes) {
        Fixture f = new Fixture();
        long origen = f.idConjunto(nombreOrigen);
        var filas = f.gestorOpciones.opcionesParaGrilla(origen);
        var originales = f.gestorOpciones.opcionesParaAlta(origen);
        igual(puntajes.size(), filas.size());
        for (int i = 0; i < filas.size(); i++) {
            igual(i + 1, filas.get(i).getOrden());
            igual(originales.get(i).getId(), filas.get(i).getId());
            filas.get(i).setPuntaje(puntajes.get(i));
        }
        f.guardarGrilla(origen, filas);

        var resultados = f.buscar(" datos ", "comunic", " pregunta nueva ");
        igual(1, resultados.size());
        PreguntaDTO fila = resultados.getFirst();
        igual("PREGUNTA NUEVA", fila.getNombre());
        igual("Comunicación", fila.getFactor().getNombre());
        igual("Datos", fila.getFactor().getCompetencia().getNombre());
        afirmar(fila.getId() != origen, "Se sobrescribió la pregunta de origen.");
        Pregunta creada = f.gestorPreguntas.obtenerPregunta(fila.getId());
        igual(tipo, creada.getTipo());
        igual("¿CÓMO LO RESOLVÉS?", creada.getEnunciado());
        igual("", creada.getDescripcion());
        igual(f.factor.getId(), creada.getFactor().getId());
        igual(f.competencia.getId(), creada.getCompetencia().getId());
        igual(puntajes, creada.getOpciones().stream().map(OpcionRespuesta::getPuntaje).toList());

        var propias = opcionDAO.obtenerOpcionesPorVersion(fila.getId(), 1);
        igual(puntajes.size(), propias.size());
        var idsOriginales = originales.stream().map(OpcionRespuesta::getId).toList();
        for (int i = 0; i < propias.size(); i++) {
            var opcion = propias.get(i);
            igual(true, opcion.getActivo());
            igual(i + 1, opcion.getOrden());
            igual(originales.get(i).getTexto(), opcion.getTexto());
            igual(creada.getOpciones().get(i).getId(), opcion.getId());
            afirmar(!idsOriginales.contains(opcion.getId()), "Se reutilizó una opción de origen.");
        }
        var origenActual = f.gestorOpciones.opcionesParaGrilla(origen);
        igual(idsOriginales, origenActual.stream().map(OpcionRespuestaDTO::getId).toList());
        igual(originales.stream().map(OpcionRespuesta::getPuntaje).toList(),
                origenActual.stream().map(OpcionRespuestaDTO::getPuntaje).toList());
        igual(fila.getId(), f.idConjunto(fila.getNombre()));
    }

    private static void origenInexistente() {
        Fixture f = new Fixture();
        var filas = f.gestorOpciones.opcionesParaGrilla(f.idConjunto("Escala"));
        igual(List.of(), f.gestorOpciones.opcionesParaGrilla(-1L));
        esperar(IllegalStateException.class, () -> f.guardarGrilla(-1L, filas));
        igual(List.of(), f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()));
    }

    private static void grillaInvalida() {
        Fixture f = new Fixture();
        long origen = f.idConjunto("COOPERACIÓN 1");
        var filas = f.gestorOpciones.opcionesParaGrilla(origen);
        // Mismos textos y ponderaciones, pero las opciones pertenecen a otra pregunta.
        var ajenas = f.gestorOpciones.opcionesParaGrilla(f.idConjunto("PRIORIDADES 1"));
        var primera = filas.getFirst();
        var otroTexto = new OpcionRespuestaDTO(primera.getId(), "Otro texto", primera.getPuntaje(), primera.getOrden());
        var otroOrden = new OpcionRespuestaDTO(primera.getId(), primera.getTexto(), primera.getPuntaje(), 4);
        for (var invalidas : List.of(ajenas, filas.subList(0, 2),
                List.of(otroTexto, filas.get(1), filas.get(2)), List.of(otroOrden, filas.get(1), filas.get(2)))) {
            String mensaje = esperarMensaje(IllegalArgumentException.class, () -> f.guardarGrilla(origen, invalidas));
            afirmar(mensaje.contains("opciones de respuesta cambiaron"), mensaje);
        }
        igual(List.of(), f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()));
    }

    private static void buscarCompetenciasActivas() {
        Fixture f = new Fixture();
        igual(2, competenciaDAO.buscarCompetencias("datos").size());
        List<Competencia> resultados = f.gestorCompetencias.buscarCompetencias("datos");
        igual(1, resultados.size());
        igual(f.competencia.getId(), resultados.get(0).getId());
    }

    private static void buscarFactores() {
        Fixture f = new Fixture();
        List<Factor> encontrados = f.gestorFactores.buscarFactor("DATOS", "comunic");
        igual(1, encontrados.size());
        igual(f.factor.getId(), encontrados.get(0).getId());
        igual(0, f.gestorFactores.buscarFactor("datos", "no existe").size());
        igual(0, f.gestorFactores.buscarFactor("no existe", "comunic").size());
        igual(List.of(1L, 2L, 3L), f.gestorFactores.buscarFactor("i", "i").stream()
                .map(Factor::getId).toList());
        esperar(IllegalArgumentException.class, () -> f.gestorFactores.buscarFactor(" ", "comunic"));
    }

    private static void factoresDelSelector() {
        Fixture f = new Fixture();
        igual(List.of(11L, 14L), f.gestorFactores.buscarFactor(f.competencia).stream()
                .map(Factor::getId).toList());
        igual(0, f.gestorFactores.buscarFactor(competenciaDAO.obtenerCompetencia(12L)).size());
    }

    private static void buscarSoloPorFactor() {
        var gestor = new GestorFactores(factorDAO, competenciaDAO);
        var disponibles = gestor.buscarFactor(null, " A ");
        igual(List.of(1L, 2L, 3L, 20L, 21L, 22L, 11L, 14L),
                disponibles.stream().map(Factor::getId).toList());
        igual("Datos", disponibles.getLast().getCompetencia().getNombre());
        disponibles.getLast().setId(-1L);
        igual(14L, gestor.buscarFactor(null, "ANÁLISIS").getFirst().getId());
        igual(List.of(), gestor.buscarFactor(null, "%"));
        igual(List.of(), gestor.buscarFactor(null, "_"));
        igual(List.of(), factorDAO.obtenerFactoresPorCompetencia(null, null));
        esperar(IllegalArgumentException.class, () -> gestor.buscarFactor(null, " "));
    }

    private static void factorSinCompetenciaDAO() {
        GestorFactores gestor = new GestorFactores(factorDAO);
        esperar(IllegalStateException.class, () -> gestor.buscarFactor("Datos", "Comunicación"));
    }

    private static void altaCorrecta() {
        Fixture f = new Fixture();
        f.gestorPreguntas.darDeAltaPregunta(f.competencia, f.factor, "  liderazgo ", "  ¿Lidera? ",
                " descripción ", opcionesValidas(), TipoPregunta.ESCALA);
        Pregunta guardada = f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).get(0);
        noNulo(guardada.getId());
        igual("LIDERAZGO", guardada.getNombre());
        igual("¿LIDERA?", guardada.getEnunciado());
        igual("DESCRIPCIÓN", guardada.getDescripcion());
        igual(TipoPregunta.ESCALA, guardada.getTipo());
        igual(f.competencia.getId(), guardada.getCompetencia().getId());
        igual(f.factor.getId(), guardada.getFactor().getId());
        igual(2, guardada.getOpciones().size());
        igual(guardada.getId(), f.competencia.getPreguntas().get(0).getId());
        igual(guardada.getId(), f.factor.getPreguntas().get(0).getId());
        contiene(guardada.getCompetencia().getPreguntas(), guardada);
        contiene(guardada.getFactor().getPreguntas(), guardada);
    }

    private static void descripcionOpcional() {
        Fixture f = new Fixture();
        f.gestorPreguntas.darDeAltaPregunta(f.competencia, f.factor, "Nombre", "Enunciado",
                null, opcionesValidas(), TipoPregunta.OPCION_MULTIPLE);
        igual("", f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).get(0).getDescripcion());
    }

    private static void limitesMaximosAceptados() {
        Fixture f = new Fixture();
        String nombre = "N".repeat(100);
        String enunciado = "E".repeat(500);
        String descripcion = "D".repeat(1000);
        alta(f, nombre, enunciado, descripcion, opcionesValidas(), TipoPregunta.ESCALA);
        Pregunta guardada = f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).get(0);
        igual(nombre, guardada.getNombre());
        igual(enunciado, guardada.getEnunciado());
        igual(descripcion, guardada.getDescripcion());
    }

    private static void longitudNormalizada() {
        Fixture f = new Fixture();
        String nombre = "A".repeat(99) + "💡";
        alta(f, " " + nombre + " ", "Enunciado");
        igual(nombre, f.buscar(null, null, nombre).getFirst().getNombre());
        // Al pasar a mayúsculas, ß se convierte en dos caracteres.
        String mensaje = esperarMensaje(IllegalArgumentException.class,
                () -> alta(f, "B".repeat(99) + "ß", "Otro enunciado"));
        afirmar(mensaje.contains("100 caracteres"), mensaje);
    }

    private static void nombreExcedido() {
        Fixture f = new Fixture();
        String mensaje = esperarMensaje(IllegalArgumentException.class, () -> alta(f,
                "N".repeat(101), "Enunciado", opcionesValidas(), TipoPregunta.ESCALA));
        afirmar(mensaje.contains("Nombre de Pregunta") && mensaje.contains("100 caracteres"), mensaje);
    }

    private static void enunciadoExcedido() {
        Fixture f = new Fixture();
        String mensaje = esperarMensaje(IllegalArgumentException.class, () -> alta(f,
                "Nombre", "E".repeat(501), opcionesValidas(), TipoPregunta.ESCALA));
        afirmar(mensaje.contains("Pregunta / enunciado") && mensaje.contains("500 caracteres"), mensaje);
    }

    private static void descripcionExcedida() {
        Fixture f = new Fixture();
        String mensaje = esperarMensaje(IllegalArgumentException.class, () -> f.gestorPreguntas.darDeAltaPregunta(
                f.competencia, f.factor, "Nombre", "Enunciado", "D".repeat(1001),
                opcionesValidas(), TipoPregunta.ESCALA));
        afirmar(mensaje.contains("Descripción") && mensaje.contains("1000 caracteres"), mensaje);
    }

    private static void informaTodosLosExcedidos() {
        Fixture f = new Fixture();
        String mensaje = esperarMensaje(IllegalArgumentException.class, () -> f.gestorPreguntas.darDeAltaPregunta(
                f.competencia, f.factor, "N".repeat(101), "E".repeat(501), "D".repeat(1001),
                opcionesValidas(), TipoPregunta.ESCALA));
        afirmar(mensaje.contains("Nombre de Pregunta")
                        && mensaje.contains("Pregunta / enunciado")
                        && mensaje.contains("Descripción"),
                "El error debe enumerar los tres campos excedidos.");
        igual(0, f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).size());
    }

    private static void omisionesYExcesos() {
        Fixture f = new Fixture();
        long origen = f.idConjunto("COOPERACIÓN 2");
        var filas = f.gestorOpciones.opcionesParaGrilla(origen);
        filas.forEach(fila -> fila.setPuntaje(null));
        String mensaje = esperarMensaje(IllegalArgumentException.class, () ->
                f.gestorPreguntas.darDeAltaPregunta(null, null, "   ", "", "D".repeat(1001), filas, origen));
        for (var campo : List.of("Competencia", "Factor", "Nombre de Pregunta", "Pregunta / enunciado",
                "Ponderación de la opción 1", "Ponderación de la opción 2", "Descripción", "1000 caracteres")) {
            afirmar(mensaje.contains(campo), "Falta informar " + campo + " en " + mensaje);
        }
    }

    private static void nombreDuplicado() {
        Fixture f = new Fixture();
        alta(f, "Liderazgo", "¿Puede liderar?");
        String mensaje = esperarMensaje(IllegalArgumentException.class,
                () -> alta(f, " LIDERAZGO ", "Otro enunciado"));
        afirmar(mensaje.contains("nombre") && !mensaje.contains("enunciado"), mensaje);
        igual(1, f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).size());
    }

    private static void nombreParcialNoEsDuplicado() {
        Fixture f = new Fixture();
        alta(f, "Liderazgo de equipo", "¿Puede liderar?");
        alta(f, "Liderazgo", "¿Lidera a otros?");
        igual(2, f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).size());
    }

    private static void enunciadoDuplicado() {
        Fixture f = new Fixture();
        alta(f, "Pregunta A", "¿Puede liderar?");
        String mensaje = esperarMensaje(IllegalArgumentException.class,
                () -> alta(f, "Pregunta B", "  ¿PUEDE LIDERAR?  "));
        afirmar(mensaje.contains("enunciado") && !mensaje.contains("nombre"), mensaje);
        igual(List.of("PREGUNTA A"), f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).stream()
                .map(Pregunta::getNombre).toList());
    }

    private static void ambosCamposDuplicados() {
        Fixture f = new Fixture();
        alta(f, "Primera", "Enunciado A");
        alta(f, "Segunda", "Enunciado B");
        String mensaje = esperarMensaje(IllegalArgumentException.class,
                () -> alta(f, "primera", "enunciado b"));
        afirmar(mensaje.contains("nombre") && mensaje.contains("enunciado"), mensaje);
        igual(2, f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).size());
    }

    private static void otroFactor() {
        Fixture f = new Fixture();
        alta(f, "Decisiones", "¿Qué harías?");
        Factor otro = f.gestorFactores.buscarFactor(f.competencia).getLast();
        f.gestorPreguntas.darDeAltaPregunta(f.competencia, otro, "Decisiones", "¿Qué harías?",
                "", opcionesValidas(), TipoPregunta.ESCALA);
        var resultados = f.buscar("datos", null, "decisiones");
        igual(List.of("Comunicación", "Análisis"),
                resultados.stream().map(p -> p.getFactor().getNombre()).toList());
        igual(2L, resultados.stream().map(PreguntaDTO::getId).distinct().count());
    }

    private static void competenciaInactiva() {
        Fixture f = new Fixture();
        Competencia inactiva = new Competencia(80L, "Inactiva", "", false,
                TipoCompetencia.ACTITUDINAL, null, null);
        Factor factor = new Factor(81L, "Factor", "", 1, true, inactiva);
        esperar(IllegalArgumentException.class, () -> f.gestorPreguntas.darDeAltaPregunta(
                inactiva, factor, "Nombre", "Enunciado", "", opcionesValidas(), TipoPregunta.ESCALA));
    }

    private static void factorInactivo() {
        Fixture f = new Fixture();
        Factor inactivo = new Factor(82L, "Inactivo", "", 1, false, f.competencia);
        esperar(IllegalArgumentException.class, () -> f.gestorPreguntas.darDeAltaPregunta(
                f.competencia, inactivo, "Nombre", "Enunciado", "", opcionesValidas(), TipoPregunta.ESCALA));
    }

    private static void factorDeOtraCompetencia() {
        Fixture f = new Fixture();
        Competencia otra = new Competencia(83L, "Otra", "", true,
                TipoCompetencia.ACTITUDINAL, null, null);
        Factor factor = new Factor(84L, "Factor", "", 1, true, otra);
        esperar(IllegalArgumentException.class, () -> f.gestorPreguntas.darDeAltaPregunta(
                f.competencia, factor, "Nombre", "Enunciado", "", opcionesValidas(), TipoPregunta.ESCALA));
    }

    private static void elementosSinId() {
        Fixture f = new Fixture();
        Competencia sinId = new Competencia(null, "Sin id", "", true,
                TipoCompetencia.ACTITUDINAL, null, null);
        Factor factorSinId = new Factor(null, "Sin id", "", 1, true, sinId);
        esperar(IllegalArgumentException.class, () -> f.gestorPreguntas.darDeAltaPregunta(
                sinId, factorSinId, "Nombre", "Enunciado", "", opcionesValidas(), TipoPregunta.ESCALA));
    }

    private static void opcionNula() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> opciones = new ArrayList<>(opcionesValidas());
        opciones.set(0, null);
        esperar(IllegalArgumentException.class, () -> alta(f, "Nombre", "Enunciado", opciones));
    }

    private static void opcionSinId() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> opciones = List.of(
                new OpcionRespuesta(null, "A", 5.0, 1, true),
                new OpcionRespuesta(51L, "B", 5.0, 2, true));
        esperar(IllegalArgumentException.class, () -> alta(f, "Nombre", "Enunciado", opciones));
    }

    private static void opcionInactiva() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> opciones = List.of(
                new OpcionRespuesta(51L, "A", 5.0, 1, true),
                new OpcionRespuesta(52L, "B", 5.0, 2, false));
        esperar(IllegalArgumentException.class, () -> alta(f, "Nombre", "Enunciado", opciones));
    }

    private static void puntajeNulo() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> opciones = List.of(
                new OpcionRespuesta(51L, "A", null, 1, true),
                new OpcionRespuesta(52L, "B", 10.0, 2, true));
        esperar(IllegalArgumentException.class, () -> alta(f, "Nombre", "Enunciado", opciones));
    }

    private static void puntajeNegativo() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> opciones = List.of(
                new OpcionRespuesta(51L, "A", -1.0, 1, true),
                new OpcionRespuesta(52L, "B", 11.0, 2, true));
        esperar(IllegalArgumentException.class, () -> alta(f, "Nombre", "Enunciado", opciones));
    }

    private static void sumaIncorrecta() {
        Fixture f = new Fixture();
        List<OpcionRespuesta> opciones = List.of(
                new OpcionRespuesta(51L, "A", 4.0, 1, true),
                new OpcionRespuesta(52L, "B", 5.0, 2, true));
        esperar(IllegalArgumentException.class, () -> alta(f, "Nombre", "Enunciado", opciones));
    }

    private static void opcionesInvalidas() {
        var primera = new OpcionRespuesta(1L, "A", 10.0, 1, true);
        errorEnAlta("Nombre", "Enunciado", List.of(primera), TipoPregunta.ESCALA);
        for (var segunda : List.of(new OpcionRespuesta(1L, "B", 0.0, 2, true),
                new OpcionRespuesta(2L, "B", 0.0, 1, true),
                new OpcionRespuesta(2L, "B", 0.0, null, true),
                new OpcionRespuesta(2L, "  ", 0.0, 2, true))) {
            errorEnAlta("Nombre", "Enunciado", List.of(primera, segunda), TipoPregunta.ESCALA);
        }
    }

    private static void puntajesInvalidos() {
        Fixture f = new Fixture();
        long origen = f.idConjunto("COOPERACIÓN 2");
        var filas = f.gestorOpciones.opcionesParaGrilla(origen);
        for (Double puntaje : new Double[]{null, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            filas.getFirst().setPuntaje(puntaje);
            String mensaje = esperarMensaje(IllegalArgumentException.class, () -> f.guardarGrilla(origen, filas));
            afirmar(mensaje.contains(puntaje == null ? "Ponderación de la opción 1" : "finitos"), mensaje);
        }
        igual(List.of(), f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()));
    }

    private static void sumaExcedida() {
        Fixture f = new Fixture();
        long origen = f.idConjunto("Escala");
        var filas = f.gestorOpciones.opcionesParaGrilla(origen);
        filas.getFirst().setPuntaje(5.000000001);
        String mensaje = esperarMensaje(IllegalArgumentException.class, () -> f.guardarGrilla(origen, filas));
        afirmar(mensaje.contains("sumar 10"), mensaje);
        igual(List.of(), f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()));
    }

    private static void criteriosCU020() {
        Fixture f = new Fixture();
        var analisis = f.gestorFactores.buscarFactor(f.competencia).getLast();
        var externo = factorDAO.obtenerFactoresPorCompetencia(10L).getFirst();
        for (var factor : List.of(analisis, f.factor, externo)) {
            f.gestorPreguntas.darDeAltaPregunta(factor.getCompetencia(), factor, "Caso " + factor.getNombre(),
                    "¿Qué decidís?", "", opcionesValidas(), TipoPregunta.ESCALA);
        }
        var todas = f.buscar(null, " ", " cAsO ");
        igual(List.of("CASO FACTOR 0", "CASO COMUNICACIÓN", "CASO ANÁLISIS"),
                todas.stream().map(PreguntaDTO::getNombre).toList());
        igual(List.of("CASO COMUNICACIÓN"), f.buscar("", " COMuNIC ", null).stream()
                .map(PreguntaDTO::getNombre).toList());
        igual(2, f.buscar(" daTos ", null, null).size());
        igual(1, f.buscar("datos", "análi", "CASO").size());
        igual(List.of(), f.buscar("datos", "factor 0", "CASO"));
        igual(List.of(), f.buscar("inexistente", null, "CASO"));
        igual(List.of(), f.buscar(null, "inexistente", "CASO"));
        esperar(IllegalArgumentException.class, () -> f.buscar(" ", null, "  "));
    }

    private static void textoLiteralCU020() {
        Fixture f = new Fixture();
        alta(f, "Avance 10%_A", "Primera");
        alta(f, "Avance 100XA", "Segunda");
        for (String criterio : List.of("%", "_", "10%_a")) {
            igual(List.of("AVANCE 10%_A"), f.buscar(null, null, criterio).stream()
                    .map(PreguntaDTO::getNombre).toList());
        }
    }

    private static void catalogoInactivo() {
        Fixture f = new Fixture();
        var factorInactivo = factorDAO.obtenerFactoresPorCompetencia(11L).stream()
                .filter(factor -> !factor.getActivo()).findFirst().orElseThrow();
        var factorDeCompetenciaInactiva = factorDAO.obtenerFactoresPorCompetencia(12L).getFirst();
        // Se insertan directamente para comprobar cada filtro de lectura por separado.
        for (var factor : List.of(f.factor, factorInactivo, factorDeCompetenciaInactiva)) {
            boolean preguntaActiva = !factor.getId().equals(f.factor.getId());
            var pregunta = new Pregunta(null, "EXCLUIDA " + factor.getId(), "Enunciado", "",
                    preguntaActiva, TipoPregunta.ESCALA, factor.getCompetencia(), factor, opcionesValidas());
            f.preguntaDAO.crearPregunta(pregunta);
            igual(List.of(), f.gestorOpciones.opcionesParaGrilla(pregunta.getId()));
            esperar(IllegalStateException.class, () -> f.gestorPreguntas.obtenerPregunta(pregunta.getId()));
        }
        igual(List.of(), f.buscar(null, null, "EXCLUIDA"));
        afirmar(f.gestorOpciones.buscarConjuntos().stream().noneMatch(p -> p.getNombre().startsWith("EXCLUIDA")),
                "El selector ofreció una pregunta fuera del catálogo activo.");
    }

    private static void regresionBusquedaCU020() {
        Fixture f = new Fixture();
        alta(f, "Liderazgo de equipo", "¿Coordina al equipo?");
        alta(f, "Comunicación", "¿Se comunica con claridad?");
        igual(1, f.gestorPreguntas.buscarPregunta(f.competencia, f.factor, "liderazgo").size());
        igual(2, f.gestorPreguntas.buscarPregunta(f.factor).size());
        esperar(IllegalArgumentException.class, () -> f.gestorPreguntas.buscarPregunta(null, null, " "));
    }

    private static void lecturaDesdeBase() {
        Fixture f = new Fixture();
        alta(f, "Análisis 10%_A", "Pregunta uno");
        alta(f, "Análisis 100", "Pregunta dos");
        var coincidencias = f.gestorPreguntas.buscarPregunta(null, null, "  análisis 10%_ ");
        igual(1, coincidencias.size());
        var primera = coincidencias.get(0);
        primera.setNombre("Sin guardar");
        primera.reemplazarOpciones(List.of());
        var leidas = f.gestorPreguntas.buscarPregunta(f.competencia, null, "análisis");
        igual(2, leidas.size());
        igual("ANÁLISIS 10%_A", leidas.get(0).getNombre());
        igual(primera.getId(), leidas.get(0).getId());
        igual(f.factor.getId(), leidas.get(0).getFactor().getId());
        igual(f.factor.getId(), leidas.get(1).getFactor().getId());
        leidas.get(0).getCompetencia().setActivo(false);
        igual(true, leidas.get(1).getCompetencia().getActivo());
        igual(true, f.gestorPreguntas.buscarPregunta(f.factor).get(0).getCompetencia().getActivo());
        igual(2, leidas.get(0).getOpciones().size());
        igual(2, leidas.get(1).getOpciones().size());
        igual(1, leidas.get(0).getOpciones().get(0).getOrden());
        afirmar(!leidas.get(0).getOpciones().get(0).getId().equals(leidas.get(1).getOpciones().get(0).getId()),
                "Se mezclaron las opciones de dos preguntas.");
    }

    private static void relacionesPorClave() {
        Fixture f = new Fixture();
        var otro = f.gestorFactores.buscarFactor(f.competencia).get(1);
        var externo = factorDAO.obtenerFactoresPorCompetencia(10L).get(0);
        alta(f, "Relación uno", "Primera");
        f.gestorPreguntas.darDeAltaPregunta(externo.getCompetencia(), externo, "Relación dos",
                "Segunda", "", opcionesValidas(), TipoPregunta.ESCALA);
        f.gestorPreguntas.darDeAltaPregunta(f.competencia, otro, "Relación tres",
                "Tercera", "", opcionesValidas(), TipoPregunta.ESCALA);
        var leidas = f.gestorPreguntas.buscarPregunta(null, null, "relación");
        igual(List.of(11L, 20L, 14L), leidas.stream().map(p -> p.getFactor().getId()).toList());
        igual(List.of(11L, 10L, 11L), leidas.stream().map(p -> p.getCompetencia().getId()).toList());
        for (var p : leidas) {
            igual(p.getCompetencia(), p.getFactor().getCompetencia());
            contiene(p.getFactor().getPreguntas(), p);
            contiene(p.getCompetencia().getPreguntas(), p);
        }
    }

    private static void bajaLogica() {
        Fixture f = new Fixture();
        alta(f, "Pregunta de baja", "Enunciado");
        var p = f.gestorPreguntas.buscarPregunta(null, f.factor, "baja").get(0);
        f.preguntaDAO.eliminarPregunta(p.getId());
        igual(0, f.gestorPreguntas.buscarPregunta(f.factor).size());
        igual(0, f.gestorPreguntas.buscarPregunta(null, null, "Pregunta de baja").size());
        var baja = f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).get(0);
        igual(false, baja.getActivo());
        igual(p.getId(), baja.getId());
        igual(p.getOpciones().get(0).getId(), baja.getOpciones().get(0).getId());
        esperar(IllegalArgumentException.class, () -> f.preguntaDAO.modificarPregunta(p, false));
    }

    private static void regresionModificacionCU022() {
        Fixture f = new Fixture();
        alta(f, "Pregunta A", "Enunciado A");
        alta(f, "Pregunta B", "Enunciado B");
        List<Pregunta> preguntas = f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId());
        Pregunta a = preguntas.get(0);
        Long idOriginal = a.getId();
        f.gestorPreguntas.modificarPregunta(a, TipoPregunta.VERDADERO_FALSO,
                "Pregunta A modificada", "Enunciado A modificado", "", opcionesValidas());
        igual(idOriginal, a.getId());
        igual(TipoPregunta.VERDADERO_FALSO, a.getTipo());
        var guardada = f.gestorPreguntas.buscarPregunta(f.competencia, f.factor, "modificada").get(0);
        igual(idOriginal, guardada.getId());
        igual(TipoPregunta.VERDADERO_FALSO, guardada.getTipo());
        esperar(IllegalArgumentException.class, () -> f.gestorPreguntas.modificarPregunta(a,
                TipoPregunta.ESCALA, "Nombre diferente", "Enunciado B", "", opcionesValidas()));
    }

    private static void regresionLongitudCU022() {
        Fixture f = new Fixture();
        alta(f, "Pregunta", "Enunciado");
        Pregunta pregunta = f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).get(0);
        String nombreOriginal = pregunta.getNombre();
        esperar(IllegalArgumentException.class, () -> f.gestorPreguntas.modificarPregunta(pregunta,
                TipoPregunta.ESCALA, "N".repeat(51), "Otro enunciado", "", opcionesValidas()));
        igual(nombreOriginal, pregunta.getNombre());
    }

    private static void regresionEvaluabilidadCU025() {
        Fixture f = new Fixture();
        Factor segundoFactor = f.gestorFactores.buscarFactor(f.competencia).get(1);
        GestorCompetencias gestorCompetencias = f.gestorCompetencias;
        Puesto puesto = new Puesto("P-1", "Analista", "", true, new Empresa("Empresa"),
                List.of(new CompetenciaRequerida(f.competencia, 5.0)));

        // Sin preguntas en ningún factor, la competencia no es evaluable.
        igual(1, gestorCompetencias.validarCompetencia(puesto).size());

        // Con al menos un factor con 2 preguntas activas, la competencia ya es evaluable (CU025 - 9.A).
        alta(f, "Pregunta 1", "Enunciado 1");
        alta(f, "Pregunta 2", "Enunciado 2");
        igual(0, gestorCompetencias.validarCompetencia(puesto).size());

        f.gestorPreguntas.darDeAltaPregunta(f.competencia, segundoFactor, "Pregunta 3", "Enunciado 3",
                "", opcionesValidas(), TipoPregunta.ESCALA);
        f.gestorPreguntas.darDeAltaPregunta(f.competencia, segundoFactor, "Pregunta 4", "Enunciado 4",
                "", opcionesValidas(), TipoPregunta.ESCALA);
        igual(0, gestorCompetencias.validarCompetencia(puesto).size());
    }

    private static void errorEnAlta(String nombre, String enunciado, List<OpcionRespuesta> opciones,
                                    TipoPregunta tipo) {
        Fixture f = new Fixture();
        esperar(IllegalArgumentException.class, () -> alta(f, nombre, enunciado, opciones, tipo));
        igual(0, f.preguntaDAO.obtenerPreguntasPorFactor(f.factor.getId()).size());
    }

    private static void alta(Fixture f, String nombre, String enunciado) {
        alta(f, nombre, enunciado, opcionesValidas(), TipoPregunta.ESCALA);
    }

    private static void alta(Fixture f, String nombre, String enunciado,
                             List<OpcionRespuesta> opciones) {
        alta(f, nombre, enunciado, opciones, TipoPregunta.ESCALA);
    }

    private static void alta(Fixture f, String nombre, String enunciado,
                             List<OpcionRespuesta> opciones, TipoPregunta tipo) {
        f.gestorPreguntas.darDeAltaPregunta(f.competencia, f.factor, nombre, enunciado,
                "Descripción", opciones, tipo);
    }

    private static void alta(Fixture f, String nombre, String enunciado, String descripcion,
                             List<OpcionRespuesta> opciones, TipoPregunta tipo) {
        f.gestorPreguntas.darDeAltaPregunta(f.competencia, f.factor, nombre, enunciado,
                descripcion, opciones, tipo);
    }

    private static List<OpcionRespuesta> opcionesValidas() {
        return List.of(new OpcionRespuesta(101L, "Bajo", 4.0, 2, true),
                new OpcionRespuesta(102L, "Alto", 6.0, 1, true));
    }

    private static void probar(String nombre, Runnable prueba) {
        ejecutadas++;
        try {
            CatalogoPruebas.aislar(base, prueba);
            System.out.println("OK  " + nombre);
        } catch (Throwable error) {
            fallidas++;
            System.err.println("ERROR  " + nombre + " -> " + error);
        }
    }

    private static void esperar(Class<? extends Throwable> tipoEsperado, Runnable accion) {
        esperarMensaje(tipoEsperado, accion);
    }

    private static String esperarMensaje(Class<? extends Throwable> tipoEsperado, Runnable accion) {
        try {
            accion.run();
        } catch (Throwable error) {
            if (tipoEsperado.isInstance(error)) return error.getMessage();
            throw new AssertionError("Se esperaba " + tipoEsperado.getSimpleName()
                    + " pero se recibió " + error.getClass().getSimpleName(), error);
        }
        throw new AssertionError("Se esperaba " + tipoEsperado.getSimpleName() + " y no se lanzó excepción.");
    }

    private static void afirmar(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
    }

    private static void igual(Object esperado, Object actual) {
        if (esperado == null ? actual != null : !esperado.equals(actual)) {
            throw new AssertionError("Esperado: " + esperado + "; actual: " + actual);
        }
    }

    private static void noNulo(Object valor) {
        if (valor == null) throw new AssertionError("Se esperaba un valor no nulo.");
    }

    private static void contiene(List<?> elementos, Object esperado) {
        if (!elementos.contains(esperado)) throw new AssertionError("No se encontró el elemento esperado.");
    }

    private static final class Fixture {
        private final Factor factor = factorDAO.obtenerFactoresPorCompetencia(11L).get(0);
        private final Competencia competencia = factor.getCompetencia();
        private final PreguntaDAO preguntaDAO = new PreguntaDAOSQL(base, opcionDAO);
        private final GestorPreguntas gestorPreguntas = new GestorPreguntas(preguntaDAO);
        private final GestorFactores gestorFactores = new GestorFactores(factorDAO, competenciaDAO);
        private final GestorCompetencias gestorCompetencias = new GestorCompetencias(
                competenciaDAO, gestorFactores, gestorPreguntas);
        private final GestorOpcionesRespuesta gestorOpciones = new GestorOpcionesRespuesta(opcionDAO);

        private long idConjunto(String nombre) {
            return gestorOpciones.buscarConjuntos().stream().filter(p -> p.getNombre().equals(nombre))
                    .findFirst().orElseThrow(() -> new AssertionError("Falta el conjunto " + nombre)).getId();
        }

        private void guardarGrilla(long origen, List<OpcionRespuestaDTO> filas) {
            gestorPreguntas.darDeAltaPregunta(competencia, factor, "  Pregunta nueva ", " ¿Cómo lo resolvés? ",
                    "", filas, origen);
        }

        private List<PreguntaDTO> buscar(String competencia, String factor, String nombre) {
            return gestorPreguntas.buscarPorCriterios(competencia, factor, nombre, gestorCompetencias, gestorFactores);
        }
    }
}
