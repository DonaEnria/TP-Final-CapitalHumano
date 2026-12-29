package com.capitalhumano.ui;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;

final class PreguntasUI {
  private static final int MAX_CRITERIO_BUSQUEDA = 100;
  private static final int MAX_NOMBRE_ALTA = 100;
  private static final int MAX_PREGUNTA_ALTA = 500;
  private static final int MAX_DESCRIPCION_ALTA = 1000;
  final Aplicacion a;

  PreguntasUI(Aplicacion a) {
    this.a = a;
  }

  void buscar() {
    buscar("", "", "", false);
  }

  private TextField criterioBusqueda(String pista, String valor) {
    var campo = Aplicacion.texto(pista);
    campo.setTextFormatter(new TextFormatter<>(cambio -> {
      String texto = cambio.getControlNewText();
      if (texto.codePointCount(0, texto.length()) <= MAX_CRITERIO_BUSQUEDA) return cambio;
      a.fallo("Cada criterio de búsqueda admite hasta " + MAX_CRITERIO_BUSQUEDA + " caracteres.");
      return null;
    }));
    campo.setText(valor == null ? "" : valor);
    return campo;
  }

  void buscar(String c, String f, String n, boolean ejecutar) {
    a.pagina("Gestionar preguntas", a::menu);
    var comp = criterioBusqueda("Escribí una competencia", c);
    var factor = criterioBusqueda("Escribí un factor", f);
    var nombre = criterioBusqueda("Escribí una pregunta", n);
    TableView<PreguntaDTO> t = Aplicacion.tabla(List.of());
    Aplicacion.col(t, "Competencia", p -> p.getFactor().getCompetencia().getNombre());
    Aplicacion.col(t, "Factor", p -> p.getFactor().getNombre());
    Aplicacion.col(t, "Pregunta", PreguntaDTO::getNombre);
    Runnable filtrar =
        () -> t.getItems().setAll(a.sesion.preguntas.buscarPorCriterios(
            comp.getText(), factor.getText(), nombre.getText(),
            a.sesion.catalogo, a.sesion.gestorFactores));
    Runnable volver = () -> buscar(comp.getText(), factor.getText(), nombre.getText(), true);
    Button modificar =
        a.secundario("Modificar", () -> {
          var fila = t.getSelectionModel().getSelectedItem();
          editar(a.sesion.preguntas.obtenerPregunta(fila.getId()), volver);
        });
    Button eliminar =
        a.secundario(
            "Eliminar",
            () -> {
              var p = t.getSelectionModel().getSelectedItem();
              if (a.confirmar(
                  "Eliminar pregunta",
                  "¿Está seguro que desea eliminar la pregunta "
                      + p.getNombre()
                      + "? Esta acción es definitiva y no se puede deshacer.",
                  "Eliminar",
                  "Cancelar")) {
                a.sesion.preguntas.darDeBajaPregunta(a.sesion.preguntas.obtenerPregunta(p.getId()));
                filtrar.run();
                a.informar("Pregunta eliminada con éxito.");
              }
            });
    modificar.disableProperty().bind(t.getSelectionModel().selectedItemProperty().isNull());
    eliminar.disableProperty().bind(modificar.disableProperty());
    a.cuerpo
        .getChildren()
        .addAll(
            Aplicacion.fila(
                Aplicacion.campo("Competencia", comp),
                Aplicacion.campo("Factor", factor),
                Aplicacion.campo("Pregunta", nombre)),
            Aplicacion.fila(
                a.accion("Buscar", filtrar), a.accion("Nuevo", () -> alta(volver))),
            Aplicacion.titulo("Resultados"),
            t);
    a.pie(modificar, eliminar);
    // Al volver sin filtros se conserva la grilla inicial. Al pulsar Buscar valida el gestor.
    if (ejecutar && (!comp.getText().isBlank() || !factor.getText().isBlank() || !nombre.getText().isBlank())) {
      filtrar.run();
    }
  }

  void editar(Pregunta p) {
    editar(p, this::buscar);
  }

  private VBox campoContado(String etiqueta, TextInputControl entrada, int maximo) {
    VBox box = Aplicacion.campo(etiqueta, entrada);
    Label cuenta = new Label();
    cuenta.textProperty().bind(entrada.lengthProperty().asString("%d / " + maximo));
    cuenta.getStyleClass().add("contador");
    box.getChildren().add(cuenta);
    return box;
  }

  /** CU021. Los controles se crean de nuevo al elegir cargar otra pregunta. */
  private void alta(Runnable volver) {
    a.pagina("Dar de alta pregunta", null);
    a.cuerpo.setSpacing(10);
    var espacio = new Region();
    HBox.setHgrow(espacio, Priority.ALWAYS);
    var obligatorios = new Label("* Campos obligatorios");
    obligatorios.getStyleClass().add("contador");
    a.cuerpo.getChildren().add(0, Aplicacion.fila(
        a.boton("Menú principal", a::menu, "link"), new Label("›"),
        a.boton("Gestionar preguntas", volver, "link"), new Label("›"),
        a.boton("Dar de alta pregunta", () -> alta(volver), "link"), espacio, obligatorios));

    var competencia = Aplicacion.combo(a.sesion.catalogo.buscarCompetencias(""),
        Competencia::getNombre, "Seleccione una competencia");
    var factor = Aplicacion.combo(List.<Factor>of(), Factor::getNombre, "Seleccione un factor");
    factor.setDisable(true);
    competencia.valueProperty().addListener((obs, anterior, nueva) -> {
      factor.getSelectionModel().clearSelection();
      factor.getItems().clear();
      factor.setDisable(true);
      factor.setPromptText("Seleccione un factor");
      if (nueva == null) return;
      try {
        factor.getItems().setAll(a.sesion.gestorFactores.buscarFactor(nueva));
        if (factor.getItems().isEmpty()) factor.setPromptText("Sin factores disponibles");
        else factor.setDisable(false);
      } catch (IllegalStateException ex) {
        a.fallo("No se pudieron cargar los factores de la competencia.");
      }
    });

    var nombre = Aplicacion.texto("Nombre de la pregunta");
    var enunciado = new TextArea();
    enunciado.setPromptText("Escribí la pregunta");
    var descripcion = new TextArea();
    descripcion.setPromptText("Escribí una descripción opcional");
    var conjunto = selectorConjuntos();
    var total = new Label();
    var tabla = tablaOpcionesAlta(conjunto, total);

    var campoCompetencia = new CampoAlta("Competencia", competencia, 0, true);
    var campoFactor = new CampoAlta("Factor", factor, 0, true);
    var campoNombre = new CampoAlta("Nombre", nombre, MAX_NOMBRE_ALTA, true);
    var campoPregunta = new CampoAlta("Pregunta", enunciado, MAX_PREGUNTA_ALTA, true);
    var campoDescripcion = new CampoAlta("Descripción", descripcion, MAX_DESCRIPCION_ALTA, false);
    var campoRespuesta = new CampoAlta("Conjunto de respuestas", conjunto, 0, true);
    var campos = List.of(campoCompetencia, campoFactor, campoNombre,
        campoPregunta, campoDescripcion, campoRespuesta);
    total.setMaxWidth(230);
    a.cuerpo.getChildren().addAll(
        Aplicacion.fila(campoCompetencia, campoFactor, campoNombre),
        Aplicacion.fila(campoPregunta, campoDescripcion),
        Aplicacion.fila(campoRespuesta, total), tabla);

    var cancelar = a.secundario("Cancelar", () -> {
      if (a.confirmar("Cancelar alta", "¿Desea salir sin guardar la pregunta?",
          "Salir sin guardar", "Seguir editando")) volver.run();
    });
    configurarArea(enunciado, nombre, descripcion);
    configurarArea(descripcion, enunciado, conjunto.isDisabled() ? cancelar : conjunto);
    var generar = a.secundario("Generar con IA", () ->
        generar(competencia.getValue(), factor.getValue(), descripcion.getText(),
            conjunto.getValue() == null ? null : a.sesion.preguntas.tipoDeConjunto(conjunto.getValue().getId())));
    var guardar = a.accion("Guardar", () -> {
      validarFormulario(campos, conjunto.getValue(), tabla.getItems());
      try {
        a.sesion.preguntas.darDeAltaPregunta(
            competencia.getValue(), factor.getValue(), nombre.getText(), enunciado.getText(),
            descripcion.getText(), tabla.getItems(), conjunto.getValue().getId());
      } catch (IllegalArgumentException ex) {
        String mensaje = ex.getMessage();
        if (mensaje == null || !mensaje.startsWith("Ya existe una coincidencia")) throw ex;
        java.awt.Toolkit.getDefaultToolkit().beep();
        if (a.confirmar("Pregunta duplicada", mensaje + "\n¿Qué desea hacer?",
            "Salir sin guardar", "Seguir editando")) volver.run();
        else if (mensaje.contains("nombre")) nombre.requestFocus();
        else enunciado.requestFocus();
        return;
      }
      if (a.confirmar("Pregunta guardada",
          "La pregunta «" + nombre.getText().strip() + "» se creó correctamente. ¿Desea cargar otra?",
          "Sí", "No")) alta(volver);
      else volver.run();
    });
    a.pie(cancelar, generar, guardar);
  }

  // En un TextArea, Tab normalmente inserta una tabulación en el texto.
  private static void configurarArea(TextArea area, Control anterior, Control siguiente) {
    area.setPrefRowCount(2);
    area.setWrapText(true);
    area.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
      if (evento.getCode() == KeyCode.TAB && !evento.isControlDown() && !evento.isAltDown()) {
        (evento.isShiftDown() ? anterior : siguiente).requestFocus();
        evento.consume();
      }
    });
  }

  /** Presenta el contador y el aviso debajo del control sin ocultar el texto ingresado. */
  private static final class CampoAlta extends VBox {
    private final String nombre;
    private final Control entrada;
    private final int maximo;
    private final boolean obligatorio;
    private final Label aviso = new Label();
    private final Label contador = new Label();

    CampoAlta(String nombre, Control entrada, int maximo, boolean obligatorio) {
      super(4);
      this.nombre = nombre;
      this.entrada = entrada;
      this.maximo = maximo;
      this.obligatorio = obligatorio;
      var etiqueta = new Label(nombre + (obligatorio ? " *" : ""));
      etiqueta.setLabelFor(entrada);
      entrada.setMaxWidth(Double.MAX_VALUE);
      entrada.setMinWidth(0);
      setMinWidth(0);
      setPrefWidth(0);
      HBox.setHgrow(this, Priority.ALWAYS);
      aviso.getStyleClass().add("contador");
      contador.getStyleClass().add("contador");
      aviso.setStyle("-fx-text-fill: #a02621;");
      var espacio = new Region();
      HBox.setHgrow(espacio, Priority.ALWAYS);
      getChildren().addAll(etiqueta, entrada, new HBox(4, aviso, espacio, contador));
      if (entrada instanceof TextInputControl texto) {
        texto.setTextFormatter(new TextFormatter<>(cambio -> {
          if (cambio.isContentChange()) {
            String original = cambio.getText();
            String mayusculas = original.toUpperCase(Locale.ROOT);
            cambio.setText(mayusculas);
            if (mayusculas.length() != original.length()) {
              int fin = cambio.getRangeStart() + mayusculas.length();
              cambio.selectRange(fin, fin);
            }
          }
          return cambio;
        }));
        texto.textProperty().addListener((obs, anterior, nuevo) -> actualizar(false));
      } else if (entrada instanceof ComboBox<?> lista) {
        lista.valueProperty().addListener((obs, anterior, nuevo) -> actualizar(false));
      }
      actualizar(false);
    }

    String actualizar(boolean alGuardar) {
      String error = "";
      boolean vacio;
      if (entrada instanceof TextInputControl texto) {
        String valor = Objects.toString(texto.getText(), "").strip();
        int longitud = valor.codePointCount(0, valor.length());
        contador.setText(longitud + " / " + maximo);
        vacio = valor.isEmpty();
        if (longitud > maximo) error = "Máximo " + maximo + " caracteres";
      } else {
        vacio = ((ComboBox<?>) entrada).getValue() == null;
      }
      if (alGuardar && obligatorio && vacio) error = "Campo obligatorio";
      aviso.setText(error);
      entrada.setStyle(error.isEmpty() ? "" : "-fx-border-color: #b83232;");
      if (error.isEmpty()) return "";
      return vacio ? nombre : nombre + " (máximo " + maximo + " caracteres)";
    }
  }

  private static void validarFormulario(List<CampoAlta> campos, PreguntaDTO conjunto,
                                         List<OpcionRespuestaDTO> opciones) {
    List<String> errores = new ArrayList<>();
    for (var campo : campos) {
      String error = campo.actualizar(true);
      if (!error.isEmpty()) errores.add(error);
    }
    if (conjunto != null && opciones.isEmpty()) errores.add("Seleccioná un conjunto con opciones disponibles");
    for (var fila : opciones) {
      if (fila.getPuntaje() == null) errores.add("Ponderación de la opción " + fila.getOrden() + " (ingresá un número)");
    }
    if (!errores.isEmpty()) throw new IllegalArgumentException(
        "Completá o corregí los campos indicados. " + String.join(" · ", errores));
  }

  private ComboBox<PreguntaDTO> selectorConjuntos() {
    var conjuntos = a.sesion.respuestas.buscarConjuntos();
    var selector = Aplicacion.combo(
        conjuntos,
        origen -> origen.getNombre() + " · " + origen.getFactor().getNombre()
            + " · " + origen.getFactor().getCompetencia().getNombre(),
        conjuntos.isEmpty() ? "No hay conjuntos disponibles" : "Seleccione una pregunta de origen");
    selector.setDisable(conjuntos.isEmpty());
    return selector;
  }

  private TableView<OpcionRespuestaDTO> tablaOpcionesAlta(ComboBox<PreguntaDTO> conjunto, Label total) {
    TableView<OpcionRespuestaDTO> tabla = Aplicacion.tabla(List.of());
    var aviso = new Label(conjunto.getItems().isEmpty()
        ? "No hay conjuntos de respuestas disponibles."
        : "Seleccioná una pregunta de origen para ver sus opciones.");
    tabla.setPlaceholder(aviso);
    tabla.setFixedCellSize(42);
    tabla.setPrefHeight(210);
    tabla.setFocusTraversable(false);
    tabla.visibleProperty().bind(conjunto.valueProperty().isNotNull().or(conjunto.disabledProperty()));
    tabla.managedProperty().bind(tabla.visibleProperty());
    Aplicacion.col(tabla, "Orden", OpcionRespuestaDTO::getOrden);
    Aplicacion.col(tabla, "Descripción", OpcionRespuestaDTO::getTexto);
    tabla.getColumns().get(0).setMaxWidth(90);

    var peso = new TableColumn<OpcionRespuestaDTO, OpcionRespuestaDTO>("Ponderación");
    peso.setCellValueFactory(fila -> new ReadOnlyObjectWrapper<>(fila.getValue()));
    peso.setCellFactory(columna -> new CeldaPonderacion(() -> mostrarTotal(tabla.getItems(), total)));
    peso.setMinWidth(135);
    peso.setMaxWidth(180);
    tabla.getColumns().add(peso);
    tabla.getColumns().forEach(columna -> {
      columna.setSortable(false);
      columna.setReorderable(false);
    });
    conjunto.valueProperty().addListener((observable, anterior, nuevo) -> {
      tabla.getItems().clear();
      total.setText("");
      if (nuevo == null) {
        aviso.setText("Seleccioná una pregunta de origen para ver sus opciones.");
        return;
      }
      aviso.setText("El conjunto seleccionado ya no está disponible.");
      try {
        tabla.getItems().setAll(a.sesion.respuestas.opcionesParaGrilla(nuevo.getId()));
        if (!tabla.getItems().isEmpty()) mostrarTotal(tabla.getItems(), total);
      } catch (IllegalStateException ex) {
        aviso.setText("No se pudieron cargar las opciones.");
        a.fallo(aviso.getText());
      }
    });
    return tabla;
  }

  // Es una ayuda visual. GestorPreguntas valida las ponderaciones antes de persistir.
  private static void mostrarTotal(List<OpcionRespuestaDTO> opciones, Label total) {
    BigDecimal suma = BigDecimal.ZERO;
    for (var opcion : opciones) {
      if (opcion.getPuntaje() == null || !Double.isFinite(opcion.getPuntaje())) {
        total.setText("Revisá las ponderaciones");
        return;
      }
      suma = suma.add(BigDecimal.valueOf(opcion.getPuntaje()));
    }
    total.setText("Total " + suma.stripTrailingZeros().toPlainString().replace('.', ',') + " / 10 puntos");
  }

  private static final class CeldaPonderacion extends TableCell<OpcionRespuestaDTO, OpcionRespuestaDTO> {
    private static final Pattern DECIMAL = Pattern.compile("[+-]?(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)");
    private final TextField campo = Aplicacion.texto("0");

    CeldaPonderacion(Runnable actualizarTotal) {
      campo.setAlignment(Pos.CENTER_RIGHT);
      // La última edición debe llegar al DTO aunque todavía tenga el foco.
      campo.textProperty().addListener((observable, anterior, texto) -> {
        OpcionRespuestaDTO fila = getItem();
        if (fila == null) return;
        String valor = texto.strip();
        double numero = DECIMAL.matcher(valor).matches()
            ? Double.parseDouble(valor.replace(',', '.')) : Double.NaN;
        fila.setPuntaje(Double.isFinite(numero) ? numero : null);
        campo.setStyle(fila.getPuntaje() == null ? "-fx-border-color: #b83232;" : "");
        actualizarTotal.run();
      });
    }

    @Override
    protected void updateItem(OpcionRespuestaDTO fila, boolean vacia) {
      OpcionRespuestaDTO anterior = getItem();
      super.updateItem(fila, vacia);
      if (vacia || fila == null) {
        setGraphic(null);
        return;
      }
      if (fila != anterior) {
        campo.setText(fila.getPuntaje() == null || !Double.isFinite(fila.getPuntaje()) ? "" :
            BigDecimal.valueOf(fila.getPuntaje()).stripTrailingZeros().toPlainString().replace('.', ','));
      }
      campo.setAccessibleText("Ponderación de " + fila.getTexto());
      setGraphic(campo);
    }
  }

  void editar(Pregunta p, Runnable volver) {
    if (p == null) {
      alta(volver);
      return;
    }
    a.pagina("Modificar pregunta", volver);
    var competencia =
        Aplicacion.combo(
            a.sesion.catalogo.buscarCompetencia(""),
            Competencia::getNombre,
            "Seleccione una competencia");
    var factor = Aplicacion.combo(List.<Factor>of(), Factor::getNombre, "Seleccione un factor");
    competencia
        .valueProperty()
        .addListener(
            (observable, anterior, nuevo) -> {
              factor
                  .getItems()
                  .setAll(
                      competencia.getValue() == null
                          ? List.of()
                          : a.sesion.gestorFactores.buscarFactor(competencia.getValue()));
              factor.setValue(null);
            });
    var nombre = Aplicacion.texto("Nombre de la pregunta");
    var enunciado = new TextArea();
    enunciado.setPrefRowCount(2);
    enunciado.setWrapText(true);
    var desc = new TextArea();
    desc.setPrefRowCount(2);
    desc.setWrapText(true);
    var tipo = Aplicacion.combo(
            List.of(TipoPregunta.values()),
            x -> x.name().replace('_', ' '),
            "Seleccione una respuesta");
    VBox opciones = new VBox(6);
    List<OpcionRespuesta> originales = new ArrayList<>();
    List<TextField> pesos = new ArrayList<>();
    java.util.function.Consumer<List<OpcionRespuesta>> pintar =
        lista -> {
          originales.clear();
          originales.addAll(lista);
          pesos.clear();
          opciones.getChildren().clear();
          opciones
              .getChildren()
              .add(
                  Aplicacion.titulo(
                      "Orden     Descripción                                        Ponderación"));
          for (var o : lista) {
            var l = new Label(o.getOrden() + "       " + o.getTexto());
            l.setMinWidth(310);
            var t = Aplicacion.texto("0");
            t.setPrefWidth(85);
            t.setText(String.valueOf(o.getPuntaje()));
            pesos.add(t);
            opciones.getChildren().add(Aplicacion.fila(l, t));
          }
        };
    tipo.valueProperty()
        .addListener(
            (observable, anterior, nuevo) -> {
              if (tipo.getValue() != null) pintar.accept(a.sesion.respuestas.opcionesParaAlta(tipo.getValue()));
            });
    competencia.setValue(p.getCompetencia());
    factor.getItems().setAll(p.getFactor());
    factor.setValue(p.getFactor());
    competencia.setDisable(true);
    factor.setDisable(true);
    nombre.setText(p.getNombre());
    enunciado.setText(p.getEnunciado());
    desc.setText(p.getDescripcion());
    tipo.setValue(p.getTipo());
    pintar.accept(p.getOpciones());
    a.cuerpo
        .getChildren()
        .addAll(
            Aplicacion.fila(
                Aplicacion.campo("Competencia *", competencia),
                Aplicacion.campo("Factor *", factor),
                campoContado("Nombre *", nombre, 50)),
            Aplicacion.fila(
                campoContado("Pregunta *", enunciado, 250), campoContado("Descripción", desc, 500)),
            Aplicacion.campo("Respuesta *", tipo),
            opciones);
    Button guardar =
        a.accion(
            "Guardar",
            () -> {
              List<String> faltas = new ArrayList<>();
              if (competencia.getValue() == null) faltas.add("Competencia");
              if (factor.getValue() == null) faltas.add("Factor");
              if (nombre.getText().isBlank()) faltas.add("Nombre");
              if (enunciado.getText().isBlank()) faltas.add("Pregunta");
              if (tipo.getValue() == null) faltas.add("Respuesta");
              if (!faltas.isEmpty())
                throw new IllegalArgumentException(
                    "Completá los campos: " + String.join(", ", faltas));
              List<String> largos = new ArrayList<>();
              if (nombre.getLength() > 50) largos.add("Nombre (50)");
              if (enunciado.getLength() > 250) largos.add("Pregunta (250)");
              if (desc.getLength() > 500) largos.add("Descripción (500)");
              if (!largos.isEmpty())
                throw new IllegalArgumentException(
                    "Longitud excedida: " + String.join(", ", largos));
              try {
                List<OpcionRespuesta> seleccion = new ArrayList<>();
                for (int i = 0; i < pesos.size(); i++) {
                  var o = originales.get(i);
                  double peso;
                  try {
                    peso = Double.parseDouble(pesos.get(i).getText().replace(',', '.'));
                  } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException(
                        "Ingresá una ponderación numérica por opción.");
                  }
                  if (!Double.isFinite(peso))
                    throw new IllegalArgumentException("Ponderación inválida.");
                  seleccion.add(
                      new OpcionRespuesta(o.getId(), o.getTexto(), peso, o.getOrden(), true));
                }
                a.sesion.preguntas.modificarPregunta(
                    p,
                    tipo.getValue(),
                    nombre.getText(),
                    enunciado.getText(),
                    desc.getText(),
                    seleccion);
                a.informar("Pregunta modificada con éxito.");
                volver.run();
              } catch (IllegalArgumentException ex) {
                if (!ex.getMessage().startsWith("Ya existe")) throw ex;
                if (a.confirmar(
                    "Pregunta duplicada", ex.getMessage(), "Seguir editando", "Salir sin guardar"))
                  nombre.requestFocus();
                else volver.run();
              }
            });
    Button cancelar =
        a.secundario(
            "Cancelar",
            () -> {
              if (a.confirmar(
                  "Cancelar edición",
                  "¿Desea salir sin guardar los cambios?",
                  "Salir sin guardar",
                  "Seguir editando")) volver.run();
            });
    a.pie(cancelar, guardar);
  }

  private void generar(
      Competencia actual, Factor seleccionado, String descripcion, TipoPregunta respuesta) {
    Dialog<Void> modal = new Dialog<>();
    modal.initOwner(a.ventana);
    modal.setTitle("Generar con IA");
    var c =
        Aplicacion.combo(
            a.sesion.catalogo.buscarCompetencia(""),
            Competencia::getNombre,
            "Seleccione una competencia");
    var f = Aplicacion.combo(List.<Factor>of(), Factor::getNombre, "Seleccione un factor");
    c.valueProperty()
        .addListener(
            (ob, anterior, nuevo) -> {
              f.setValue(null);
              f.getItems()
                  .setAll(nuevo == null ? List.of() : a.sesion.gestorFactores.buscarFactor(nuevo));
            });
    c.setValue(actual);
    f.setValue(seleccionado);
    var detalle = new TextArea(descripcion);
    detalle.setPrefRowCount(2);
    var opciones =
        Aplicacion.combo(
            List.of(TipoPregunta.values()),
            t -> t.name().replace('_', ' '),
            "Seleccione una respuesta");
    opciones.setValue(respuesta);
    Label aviso = new Label();
    aviso.setWrapText(true);
    var contenido =
        new VBox(
            12,
            Aplicacion.fila(Aplicacion.campo("Competencia *", c), Aplicacion.campo("Factor *", f)),
            Aplicacion.campo("Descripción *", detalle),
            Aplicacion.campo("Respuesta *", opciones),
            aviso);
    modal.getDialogPane().setContent(contenido);
    var generar = new ButtonType("Generar pregunta", ButtonBar.ButtonData.OK_DONE);
    modal
        .getDialogPane()
        .getButtonTypes()
        .addAll(new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE), generar);
    modal
        .getDialogPane()
        .lookupButton(generar)
        .addEventFilter(
            javafx.event.ActionEvent.ACTION,
            event -> {
              event.consume();
              List<String> faltan = new ArrayList<>();
              if (c.getValue() == null) faltan.add("Competencia");
              if (f.getValue() == null) faltan.add("Factor");
              if (detalle.getText().isBlank()) faltan.add("Descripción");
              if (opciones.getValue() == null) faltan.add("Respuesta");
              if (!faltan.isEmpty()) {
                aviso.setText("Completá: " + String.join(", ", faltan));
                return;
              }
              try {
                a.sesion.preguntas.generarPreguntaIA(c.getValue(), f.getValue());
              } catch (UnsupportedOperationException ex) {
                aviso.setText(
                    "El servicio de IA está pendiente de conexión. Podés cancelar y completar la"
                        + " pregunta manualmente.");
              }
            });
    modal.showAndWait();
  }
}
