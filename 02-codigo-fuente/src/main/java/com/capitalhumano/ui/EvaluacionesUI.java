package com.capitalhumano.ui;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import java.util.*;
import javafx.beans.property.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;

final class EvaluacionesUI {
  final Aplicacion a;

  EvaluacionesUI(Aplicacion a) {
    this.a = a;
  }

  static TableView<CandidatoDTO> candidatos(
      List<CandidatoDTO> datos, Set<CandidatoDTO> marcas, Set<CandidatoDTO> bloqueados) {
    var t = Aplicacion.tabla(datos);
    t.setEditable(true);
    TableColumn<CandidatoDTO, Boolean> check = new TableColumn<>("✓");
    check.setMaxWidth(46);
    check.setCellFactory(
        col ->
            new TableCell<>() {
              final CheckBox caja = new CheckBox();

              {
                caja.setOnAction(
                    e -> {
                      var c = getTableRow().getItem();
                      if (caja.isSelected()) marcas.add(c);
                      else marcas.remove(c);
                    });
              }

              protected void updateItem(Boolean value, boolean vacio) {
                super.updateItem(value, vacio);
                var c = getTableRow() == null ? null : getTableRow().getItem();
                if (vacio || c == null) {
                  setGraphic(null);
                  return;
                }
                caja.setSelected(marcas.contains(c));
                caja.setDisable(bloqueados.contains(c));
                setGraphic(caja);
              }
            });
    check.setCellValueFactory(row -> new SimpleBooleanProperty(marcas.contains(row.getValue())));
    t.getColumns().add(check);
    Aplicacion.col(t, "Apellido", CandidatoDTO::getApellido);
    Aplicacion.col(t, "Nombre", CandidatoDTO::getNombre);
    Aplicacion.col(t, "Número de candidato", CandidatoDTO::getNroCandidato);
    t.setPrefHeight(145);
    return t;
  }

  private final Map<Integer, CandidatoDTO> visibles = new HashMap<>();

  void seleccion() {
    visibles.clear();
    seleccion(new LinkedHashSet<>());
  }

  void seleccion(Set<CandidatoDTO> seleccion) {
    a.pagina("Evaluar candidatos", a::menu);
    var apellido = Aplicacion.texto("Buscá por apellido");
    var nombre = Aplicacion.texto("Buscá por nombre");
    var numero = Aplicacion.texto("Número de candidato");
    Set<CandidatoDTO> agregar = new LinkedHashSet<>(), quitar = new LinkedHashSet<>();
    var resultados = candidatos(List.of(), agregar, seleccion);
    var elegidos = candidatos(List.copyOf(seleccion), quitar, Set.of());
    Runnable refrescar =
        () -> {
          elegidos.getItems().setAll(seleccion);
          agregar.clear();
          quitar.clear();
          resultados.refresh();
          elegidos.refresh();
        };
    var mas =
        a.accion(
            "Agregar",
            () -> {
              if (agregar.isEmpty())
                throw new IllegalArgumentException("Marcá al menos un candidato.");
              seleccion.addAll(agregar);
              refrescar.run();
            });
    var menos =
        a.secundario(
            "Quitar",
            () -> {
              if (quitar.isEmpty())
                throw new IllegalArgumentException("Marcá los candidatos que querés quitar.");
              seleccion.removeAll(quitar);
              refrescar.run();
            });
    mas.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(resultados.getItems()));
    menos.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(elegidos.getItems()));
    a.cuerpo
        .getChildren()
        .addAll(
            Aplicacion.titulo("Búsqueda de candidatos"),
            Aplicacion.fila(
                Aplicacion.campo("Apellido", apellido),
                Aplicacion.campo("Nombre", nombre),
                Aplicacion.campo("Número de candidato", numero),
                a.accion(
                    "Buscar",
                    () -> {
                      if (!numero.getText().isBlank()
                          && !numero.getText().trim().matches("[0-9]{1,9}"))
                        throw new IllegalArgumentException(
                            "Ingresá un número de candidato válido.");
                      agregar.clear();
                      resultados
                          .getItems()
                          .setAll(
                              a
                                  .sesion
                                  .candidatos
                                  .buscarCandidatos(
                                      apellido.getText(),
                                      nombre.getText(),
                                      numero.getText().isBlank()
                                          ? null
                                          : Integer.valueOf(numero.getText().trim()))
                                  .stream()
                                  .map(c -> visibles.computeIfAbsent(c.getNroCandidato(), id -> c))
                                  .toList());
                    })),
            Aplicacion.titulo("Resultados de búsqueda"),
            resultados,
            mas,
            Aplicacion.titulo("Candidatos a evaluar"),
            elegidos,
            menos);
    a.pie(
        a.secundario("Cancelar", a::menu),
        a.accion(
            "Siguiente",
            () -> {
              if (seleccion.isEmpty())
                throw new IllegalArgumentException("Seleccioná uno o más candidatos.");
              var activos =
                  a.sesion.candidatos.validarCandidatos(seleccion).stream()
                      .map(c -> c.getNombre() + " " + c.getApellido())
                      .toList();
              if (!activos.isEmpty())
                throw new IllegalArgumentException(
                    "Ya tienen cuestionarios activos o en proceso: " + String.join(", ", activos));
              puesto(seleccion, null);
            }));
  }

  void puesto(Set<CandidatoDTO> seleccion, Puesto anterior) {
    a.pagina("Evaluar candidatos", () -> seleccion(seleccion));
    var combo =
        Aplicacion.combo(
            a.sesion.puestos.buscarPuesto(null, null, null), Puesto::getNombre, "Seleccione un puesto"); // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
    TextField emp = new TextField(), codigo = new TextField();
    emp.setEditable(false);
    codigo.setEditable(false);
    TableView<CompetenciaRequeridaDTO> t = Aplicacion.tabla(List.of());
    Aplicacion.col(t, "Competencia", CompetenciaRequeridaDTO::getNombreCompetencia);
    Aplicacion.col(t, "Ponderación mínima", CompetenciaRequeridaDTO::getPuntajeMinimo);
    combo
        .valueProperty()
        .addListener(
            (ob, v, p) -> {
              if (p != null) {
                emp.setText(p.getEmpresa().getNombre());
                codigo.setText(p.getCodigo());
                t.getItems().setAll(a.sesion.catalogo.buscarTodasLasCompetenciasPorPuesto(p));
              }
            });
    if (anterior != null) {
      combo.getItems().stream().filter(p -> p.getCodigo().equals(anterior.getCodigo()))
          .findFirst().ifPresent(combo::setValue);
    }
    a.cuerpo
        .getChildren()
        .addAll(
            Aplicacion.titulo("Selección de puesto"),
            Aplicacion.fila(
                Aplicacion.campo("Puesto a evaluar", combo),
                Aplicacion.campo("Empresa", emp),
                Aplicacion.campo("Código del puesto", codigo)),
            Aplicacion.titulo("Competencias requeridas"),
            t);
    a.pie(
        a.secundario("Cancelar", a::menu),
        a.secundario("Atrás", () -> seleccion(seleccion)),
        a.accion(
            "Siguiente",
            () -> {
              if (combo.getValue() == null)
                throw new IllegalArgumentException("Seleccioná un puesto.");
              try {
                var puesto = combo.getValue();
                var invalidas = a.sesion.catalogo.validarCompetencia(puesto);
                if (!invalidas.isEmpty())
                  throw new IllegalArgumentException(
                      "Competencias sin suficientes preguntas: "
                          + String.join(
                              ", ",
                              invalidas.stream()
                                  .map(CompetenciaRequeridaDTO::getNombreCompetencia)
                                  .toList()));
                confirmacion(
                    seleccion, puesto, a.sesion.cuestionarios.generarClavesAcceso(seleccion));
              } catch (IllegalArgumentException e) {
                a.informar(e.getMessage());
                a.menu();
              }
            }));
  }

  void confirmacion(Set<CandidatoDTO> seleccion, Puesto puesto, List<CandidatoDTO> claves) {
    Runnable volver = () -> {
      a.sesion.cuestionarios.limpiarClavesPendientes();
      puesto(seleccion, puesto);
    };
    Runnable cancelar = () -> {
      a.sesion.cuestionarios.limpiarClavesPendientes();
      a.menu();
    };
    a.pagina("Candidatos a evaluar", volver);
    var t = Aplicacion.tabla(claves);
    Aplicacion.col(t, "Apellido", CandidatoDTO::getApellido);
    Aplicacion.col(t, "Nombre", CandidatoDTO::getNombre);
    Aplicacion.col(t, "Tipo de documento", CandidatoDTO::getTipoDocumento);
    Aplicacion.col(t, "Nro. documento", CandidatoDTO::getNroDocumento);
    Aplicacion.col(t, "Clave de ingreso", CandidatoDTO::getClaveAcceso);
    a.cuerpo
        .getChildren()
        .addAll(Aplicacion.titulo(puesto.getNombre() + " · " + puesto.getEmpresa().getNombre()), t);
    a.pie(
        a.secundario("Cancelar", cancelar),
        a.secundario("Atrás", volver),
        a.accion(
            "Finalizar",
            () -> {
              a.sesion.cuestionarios.evaluarCandidatos(claves, puesto);
              while (a.confirmar(
                  "Evaluación guardada",
                  "¿Desea exportar las claves de ingreso a Excel?",
                  "Sí",
                  "No")) {
                var dialogo = new javafx.stage.DirectoryChooser();
                dialogo.setTitle("Guardar claves de candidatos");
                var carpeta = dialogo.showDialog(a.ventana);
                if (carpeta == null) continue;
                try {
                  a.sesion.cuestionarios.exportarResultado(
                      puesto, claves, carpeta.getAbsolutePath());
                  break;
                } catch (IllegalStateException ex) {
                  a.informar(ex.getMessage());
                }
              }
              a.menu();
            }));
  }

  void login() {
    a.pagina("Completar cuestionario", a::modos);
    var nroDoc = Aplicacion.texto("Número de DNI");
    nroDoc.setMaxWidth(310);
    var clave = Aplicacion.texto("Clave de 8 caracteres");
    clave.setMaxWidth(310);
    a.cuerpo.getChildren().addAll(
        Aplicacion.titulo("Ingrese su DNI y clave de acceso"),
        Aplicacion.campo("Número de DNI", nroDoc),
        Aplicacion.campo("Clave de acceso", clave));
    var ingresar =
        a.accion(
            "Ingresar",
            () -> {
              if (nroDoc.getText().isBlank())
                throw new IllegalArgumentException("Ingresá tu número de DNI.");
              var q = a.sesion.cuestionarios.validarIngreso(
                  "DNI", nroDoc.getText(), clave.getText());
              if (q.getFechaInicio() == null) instrucciones(q);
              else iniciar(q);
            });
    ingresar.setDefaultButton(true);
    a.pie(a.secundario("Cancelar", a::modos), ingresar);
  }

  void instrucciones(Cuestionario q) {
    a.pagina("Completar cuestionario", a::modos);
    var configuracion = a.sesion.cuestionarios.obtenerParametros(q);
    var info =
        new Label(
            configuracion.getInstruccionesCuestionario() + " Disponés de "
                + configuracion.getTiempoMaximoMinutos() + " minutos y hasta "
                + configuracion.getCantidadAccesosMaximos() + " ingresos.");
    info.setWrapText(true);
    a.cuerpo.getChildren().addAll(Aplicacion.titulo("Instrucciones del cuestionario"), info);
    a.pie(a.secundario("Cancelar", a::modos), a.accion("Aceptar", () -> iniciar(q)));
  }

  void iniciar(Cuestionario q) {
    var iniciado =
        a.sesion.cuestionarios.iniciarCuestionario(
            q.getCandidato().getTipoDocumento(), q.getCandidato().getNroDocumento(), q.getClave());
    bloque(iniciado);
  }

  void bloque(Cuestionario q) {
    Runnable salir =
        () -> {
          if (a.confirmar(
              "Salir del cuestionario", "¿Desea guardar el progreso y salir?", "Sí", "No"))
            a.modos();
        };
    a.pagina("Completar cuestionario", salir);
    var bloque = a.sesion.cuestionarios.obtenerBloquePendiente(q);
    if (bloque == null) {
      a.informar("No hay bloques pendientes para este cuestionario.");
      a.modos();
      return;
    }
    int tamBloque = Objects.requireNonNullElse(q.getCantidadPreguntasPorBloque(), 2);
    int totalItems = q.getBloques().stream().mapToInt(b -> b.getPreguntas().size()).sum();
    int inicio = q.getPosicion();
    int fin = Math.min(inicio + bloque.getPreguntas().size(), totalItems);
    ProgressBar progreso = new ProgressBar((double) inicio / Math.max(1, totalItems));
    progreso.setMaxWidth(Double.MAX_VALUE);
    a.cuerpo
        .getChildren()
        .addAll(
            Aplicacion.titulo(
                "Bloque " + bloque.getNumero() + " de " + Math.max(1, Math.ceilDiv(totalItems, tamBloque))),
            progreso);
    for (int i = 0; i < bloque.getPreguntas().size(); i++) {
      int indice = inicio + i;
      Pregunta pregunta = bloque.getPreguntas().get(i);
      VBox box = new VBox(7, Aplicacion.titulo((inicio + i + 1) + ". " + pregunta.getEnunciado()));
      ToggleGroup grupo = new ToggleGroup();
      OpcionRespuesta actual =
          bloque.getRespuestas().stream()
              .filter(r -> r.getPregunta().equals(pregunta))
              .map(RespuestaCandidato::getOpcionSeleccionada)
              .findFirst()
              .orElse(null);
      for (var op : pregunta.getOpciones()) {
        var b = new RadioButton(op.getTexto());
        b.setToggleGroup(grupo);
        b.setSelected(op.equals(actual));
        b.setOnAction(
            e -> {
              try {
                a.sesion.cuestionarios.responder(q, indice, op);
              } catch (IllegalArgumentException | IllegalStateException ex) {
                bloque(q);
                a.fallo(ex.getMessage());
              }
            });
        box.getChildren().add(b);
      }
      a.cuerpo.getChildren().add(box);
    }
    boolean esUltimo = fin >= totalItems;
    a.pie(
        a.secundario("Cancelar", salir),
        a.accion(
            esUltimo ? "Finalizar" : "Siguiente",
            () -> {
              a.sesion.cuestionarios.confirmarBloque(q);
              if (q.getEstado() == EstadoCuestionario.COMPLETADO) {
                a.informar("Cuestionario completado con éxito.");
                a.modos();
              } else bloque(q);
            }));
  }
}
