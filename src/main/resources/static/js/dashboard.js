/* ==========================================================================
   Painel de Chamados Pendentes — lógica de apresentação
   ========================================================================== */
(function () {
  "use strict";

  var CORES = {
    status: { "Em Andamento": "#3b82f6", "Designado": "#f59e0b" },
    statusPadrao: "#64748b",
    sla: { "Dentro do prazo": "#22c55e", "Em risco": "#ef4444", "Sem distribuição": "#64748b" },
    barras: ["#3b82f6", "#22d3ee", "#a855f7", "#f59e0b", "#22c55e", "#f472b6", "#60a5fa", "#facc15"]
  };

  // Centro aproximado de cada UF, usado quando o recorte não tem coordenadas.
  var CENTROS_UF = {
    AC: [-9.02, -70.81], AL: [-9.57, -36.78], AM: [-4.19, -63.14], AP: [1.41, -51.77],
    BA: [-12.58, -41.70], CE: [-5.20, -39.53], DF: [-15.78, -47.93], ES: [-19.59, -40.66],
    GO: [-15.93, -49.64], MA: [-4.96, -45.27], MG: [-18.51, -44.20], MS: [-20.77, -54.79],
    MT: [-12.64, -55.42], PA: [-3.79, -52.48], PB: [-7.24, -36.78], PE: [-8.38, -37.86],
    PI: [-7.72, -42.73], PR: [-24.89, -51.55], RJ: [-22.25, -42.66], RN: [-5.81, -36.59],
    RO: [-10.83, -63.34], RR: [1.99, -61.33], RS: [-30.03, -53.23], SC: [-27.24, -50.22],
    SE: [-10.57, -37.45], SP: [-22.19, -48.79], TO: [-10.17, -48.30]
  };

  var estado = {
    registros: [],
    meta: {},
    filtros: { modalidade: "TODOS", estado: "", status: "", faixa: "", cat1: "", designado: "", subcontratada: "", cidade: "", busca: "" },
    mapa: null,
    camada: null,
    carregado: false,
    anterior: null,
    delta: null
  };

  var $ = function (id) { return document.getElementById(id); };
  var nf = new Intl.NumberFormat("pt-BR");
  var nf1 = new Intl.NumberFormat("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 1 });

  /* ------------------------------------------------------------ utilidades */
  function esc(t) {
    return String(t == null ? "" : t).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  }

  function pct(parte, total) {
    return total ? Math.round((parte / total) * 1000) / 10 : 0;
  }

  function agrupar(lista, campo) {
    var mapa = new Map();
    lista.forEach(function (r) {
      var k = r[campo] || "Não informado";
      mapa.set(k, (mapa.get(k) || 0) + 1);
    });
    return Array.from(mapa, function (par) { return { nome: par[0], valor: par[1] }; })
      .sort(function (a, b) { return b.valor - a.valor || a.nome.localeCompare(b.nome, "pt-BR"); });
  }

  function corBarra(i) { return CORES.barras[i % CORES.barras.length]; }

  /* ------------------------------------------------------- delta entre leituras */
  /**
   * Compara a leitura atual com a anterior (mantida em memória) para saber
   * quantos WO entraram, quantos saíram e quais passaram a ser críticos.
   */
  function calcularDelta(registros) {
    var wos = new Set();
    var criticos = new Map();

    registros.forEach(function (r) {
      if (!r.wo) return;
      wos.add(r.wo);
      if (r.situacao_sla === "Em risco") criticos.set(r.wo, r);
    });

    if (!estado.anterior) {
      estado.delta = null;
      estado.anterior = { wos: wos, criticos: criticos };
      return;
    }

    var entraram = 0;
    var sairam = 0;
    var novosCriticos = [];

    wos.forEach(function (wo) {
      if (!estado.anterior.wos.has(wo)) entraram++;
    });
    estado.anterior.wos.forEach(function (wo) {
      if (!wos.has(wo)) sairam++;
    });
    criticos.forEach(function (registro, wo) {
      if (!estado.anterior.criticos.has(wo)) novosCriticos.push(registro);
    });

    estado.delta = { entraram: entraram, sairam: sairam, novosCriticos: novosCriticos };
    estado.anterior = { wos: wos, criticos: criticos };
  }

  /* -------------------------------------------------------------- filtros */
  function filtrar() {
    var f = estado.filtros;
    var busca = f.busca.trim().toLowerCase();

    return estado.registros.filter(function (r) {
      if (f.modalidade === "PRESENCIAL AUTORIZADO" && r.modalidade !== "PRESENCIAL AUTORIZADO") return false;
      if (f.modalidade === "DEMAIS" && r.modalidade === "PRESENCIAL AUTORIZADO") return false;
      if (f.estado && r.estado !== f.estado) return false;
      if (f.status && r.status !== f.status) return false;
      if (f.faixa && r.faixa !== f.faixa) return false;
      if (f.cat1 && r.cat1 !== f.cat1) return false;
      if (f.designado && r.designado !== f.designado) return false;
      if (f.subcontratada && r.subcontratada !== f.subcontratada) return false;
      if (f.cidade && r.cidade !== f.cidade) return false;
      if (busca) {
        var alvo = [r.wo, r.requisicao, r.cliente, r.cidade, r.uf, r.estado, r.pib, r.mcu,
                    r.designado, r.sumario, r.cat2, r.local].join(" ").toLowerCase();
        if (alvo.indexOf(busca) === -1) return false;
      }
      return true;
    });
  }

  /* ------------------------------------------------------------ selects */
  function preencherSelect(el, valores, rotuloTodos) {
    var atual = el.value;
    var html = '<option value="">' + rotuloTodos + "</option>";
    valores.forEach(function (v) {
      html += '<option value="' + esc(v) + '">' + esc(v) + "</option>";
    });
    el.innerHTML = html;
    if (valores.indexOf(atual) !== -1) el.value = atual;
  }

  function montarOpcoes() {
    var regs = estado.registros;
    var ordenar = function (arr) { return arr.sort(function (a, b) { return a.localeCompare(b, "pt-BR"); }); };
    var unicos = function (campo) {
      return ordenar(Array.from(new Set(regs.map(function (r) { return r[campo]; }).filter(Boolean))));
    };

    preencherSelect($("f-estado"), unicos("estado"), "Todos");
    preencherSelect($("f-status"), unicos("status"), "Todos");
    preencherSelect($("f-faixa"), ["Até 8h", "8h a 16h", "16h a 24h", "24h a 48h", "48h ou mais"], "Todas");
    preencherSelect($("f-cat1"), unicos("cat1"), "Todas");
    preencherSelect($("f-designado"), unicos("designado"), "Todos");
  }

  /* ---------------------------------------------------------------- KPIs */
  /** Texto do delta entre a leitura atual e a anterior. */
  function textoDelta() {
    if (!estado.delta) return null;
    var d = estado.delta;
    var partes = [];
    if (d.entraram) partes.push("+" + nf.format(d.entraram) + " entraram");
    if (d.sairam) partes.push("-" + nf.format(d.sairam) + " saíram");
    if (!partes.length) return { texto: "sem mudança desde a última leitura", classe: "neutro" };
    return {
      texto: partes.join(" · "),
      classe: d.entraram > d.sairam ? "sobe" : d.sairam > d.entraram ? "desce" : "neutro"
    };
  }

  function renderKpis(lista) {
    var total = lista.length;
    var andamento = lista.filter(function (r) { return r.status === "Em Andamento"; }).length;
    var designado = lista.filter(function (r) { return r.status === "Designado"; }).length;
    var criticos = lista.filter(function (r) { return r.situacao_sla === "Em risco"; }).length;

    var comTempo = lista.filter(function (r) { return typeof r.horas === "number"; });
    var soma = comTempo.reduce(function (a, r) { return a + r.horas; }, 0);
    var media = comTempo.length ? soma / comTempo.length : 0;

    var ordenado = comTempo.slice().sort(function (a, b) { return b.horas - a.horas; });
    var maior = ordenado[0];

    var horas = comTempo.map(function (r) { return r.horas; }).sort(function (a, b) { return a - b; });
    var mediana = horas.length
      ? (horas.length % 2 ? horas[(horas.length - 1) / 2]
                          : (horas[horas.length / 2 - 1] + horas[horas.length / 2]) / 2)
      : 0;

    var cards = [
      { rotulo: "Chamados no recorte", valor: nf.format(total), cor: "#3b82f6",
        pe: nf.format(estado.registros.length) + " na base completa",
        delta: textoDelta() },
      { rotulo: "Em andamento", valor: nf.format(andamento), cor: "#60a5fa",
        pe: pct(andamento, total) + "% do recorte" },
      { rotulo: "Designados", valor: nf.format(designado), cor: "#f59e0b",
        pe: pct(designado, total) + "% do recorte" },
      { rotulo: "SLA em risco (> 8h)", valor: nf.format(criticos), cor: "#ef4444", critico: true,
        pe: pct(criticos, total) + "% do recorte" },
      { rotulo: "Tempo médio", valor: nf1.format(media), cor: "#22d3ee", sufixo: "h",
        pe: "mediana " + nf1.format(mediana) + "h" },
      { rotulo: "Maior pendência", valor: maior ? nf1.format(maior.horas) : "—", cor: "#a855f7", sufixo: "h",
        pe: maior ? maior.wo + " · " + maior.uf : "sem dados" }
    ];

    $("kpis").innerHTML = cards.map(function (c) {
      return '<article class="kpi' + (c.critico ? " critico" : "") + '" style="--cor:' + c.cor + '">' +
        '<div class="rotulo">' + esc(c.rotulo) + "</div>" +
        '<div class="valor">' + esc(c.valor) + (c.sufixo ? "<small>" + c.sufixo + "</small>" : "") + "</div>" +
        '<div class="pe">' + esc(c.pe) + "</div>" +
        (c.delta ? '<div class="delta ' + c.delta.classe + '">' + esc(c.delta.texto) + "</div>" : "") +
        "</article>";
    }).join("");
  }

  /* -------------------------------------------------------------- status */
  function renderStatus(lista) {
    var total = lista.length;
    var dados = agrupar(lista, "status");
    var svg = $("donut-status");
    var raio = 50;
    var circ = 2 * Math.PI * raio;

    var anel = '<circle cx="60" cy="60" r="' + raio + '" stroke="#16213a" stroke-width="18" ' +
               'stroke-dasharray="' + circ + ' 0"></circle>';
    var desloc = 0;

    dados.forEach(function (d) {
      var cor = CORES.status[d.nome] || CORES.statusPadrao;
      var comp = total ? (d.valor / total) * circ : 0;
      anel += '<circle cx="60" cy="60" r="' + raio + '" stroke="' + cor + '" stroke-width="18" ' +
              'stroke-dasharray="' + Math.max(comp - 1.5, 0) + " " + (circ - Math.max(comp - 1.5, 0)) + '" ' +
              'stroke-dashoffset="' + (-desloc) + '"></circle>';
      desloc += comp;
    });

    svg.innerHTML = anel;
    $("donut-total").textContent = nf.format(total);

    $("legenda-status").innerHTML = dados.map(function (d) {
      var cor = CORES.status[d.nome] || CORES.statusPadrao;
      return '<li data-status="' + esc(d.nome) + '">' +
        '<span class="marca-cor" style="background:' + cor + '"></span>' +
        '<span class="nome">' + esc(d.nome) + "</span>" +
        '<span class="num">' + nf.format(d.valor) + "</span>" +
        '<span class="pct">' + pct(d.valor, total) + "%</span></li>";
    }).join("") || '<li class="vazio">Sem dados</li>';
  }

  /* ----------------------------------------------------------------- SLA */
  function renderSla(lista) {
    var total = lista.length;
    var ordem = ["Dentro do prazo", "Em risco", "Sem distribuição"];
    var contagem = {};
    ordem.forEach(function (k) { contagem[k] = 0; });
    lista.forEach(function (r) { contagem[r.situacao_sla] = (contagem[r.situacao_sla] || 0) + 1; });

    $("sla-empilhada").innerHTML = ordem.filter(function (k) { return contagem[k]; }).map(function (k) {
      return '<i style="width:' + (total ? (contagem[k] / total) * 100 : 0) + "%;background:" +
             CORES.sla[k] + '" title="' + esc(k) + ": " + contagem[k] + '"></i>';
    }).join("");

    var faixas = agrupar(lista, "faixa");
    var itens = ordem.filter(function (k) { return contagem[k] > 0; }).map(function (k) {
      return { nome: k, valor: contagem[k], cor: CORES.sla[k], filtro: null };
    });

    // detalhamento por faixa declarada na planilha
    faixas.forEach(function (f) {
      itens.push({ nome: f.nome, valor: f.valor, cor: "#475569", filtro: "faixa" });
    });

    $("lista-sla").innerHTML = itens.map(function (d) {
      var cls = d.nome === "Em risco" ? ' class="critico"' : "";
      return "<li" + cls + ' data-faixa="' + esc(d.filtro ? d.nome : "") + '">' +
        '<span class="marca-cor" style="background:' + d.cor + '"></span>' +
        '<span class="nome">' + esc(d.nome) + "</span>" +
        '<span class="num">' + nf.format(d.valor) + "</span>" +
        '<span class="pct">' + pct(d.valor, total) + "%</span></li>";
    }).join("") || '<li class="vazio">Sem dados</li>';
  }

  /* -------------------------------------------------------------- barras */
  function renderBarras(el, dados, campoFiltro, limite) {
    var topo = dados.slice(0, limite || 8);
    var max = topo.length ? topo[0].valor : 1;
    var ativo = estado.filtros[campoFiltro];

    if (!topo.length) {
      el.innerHTML = '<li class="vazio">Sem dados</li>';
      return;
    }

    el.innerHTML = topo.map(function (d, i) {
      var cor = corBarra(i);
      var sel = ativo && ativo === d.nome ? " ativo" : "";
      return '<li class="' + sel.trim() + '" data-campo="' + campoFiltro + '" data-valor="' + esc(d.nome) + '">' +
        '<div class="rotulo"><span class="nome">' + esc(d.nome) + "</span>" +
        '<span class="num">' + nf.format(d.valor) + "</span></div>" +
        '<div class="trilho"><i style="width:' + Math.max((d.valor / max) * 100, 4) +
        "%;background:" + cor + '"></i></div></li>';
    }).join("");
  }

  /* ---------------------------------------------------------------- mapa */
  function renderMapa(lista) {
    var nota = $("mapa-nota");
    var porCidade = new Map();

    lista.forEach(function (r) {
      if (r.lat == null || r.lon == null) return;
      var chave = r.cidade + "/" + r.uf;
      var item = porCidade.get(chave);
      if (!item) {
        item = { cidade: r.cidade, uf: r.uf, lat: r.lat, lon: r.lon, total: 0, critico: 0, atencao: 0, wos: [] };
        porCidade.set(chave, item);
      }
      item.total++;
      if (r.situacao_sla === "Em risco") item.critico++;
      else if (r.situacao_sla === "Em risco") item.atencao++;
      if (item.wos.length < 6) item.wos.push(r.wo);
    });

    var cidades = Array.from(porCidade.values()).sort(function (a, b) { return b.total - a.total; });
    var recorte = estado.filtros.estado ? " · " + estado.filtros.estado : "";
    nota.textContent = cidades.length + " cidades" + recorte + " · " + nf.format(lista.length) + " chamados";

    if (!window.L) {
      $("mapa").innerHTML = '<div class="vazio">Mapa indisponível (biblioteca não carregada)</div>';
      return;
    }

    if (!estado.mapa) {
      // Limites reais do território brasileiro (malha do IBGE).
      var limitesBrasil = L.latLngBounds([-33.9, -74.0], [5.4, -34.6]);
      if (window.BRASIL_MASCARA && window.BRASIL_MASCARA.limites) {
        limitesBrasil = L.latLngBounds(window.BRASIL_MASCARA.limites[0], window.BRASIL_MASCARA.limites[1]);
      }

      estado.mapa = L.map("mapa", {
        zoomControl: true, attributionControl: true, preferCanvas: true,
        worldCopyJump: false, minZoom: 3, maxZoom: 14,
        maxBounds: limitesBrasil, maxBoundsViscosity: 1.0
      }).setView([-14.5, -51.5], 4);

      estado.mapa.fitBounds(limitesBrasil);

      L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
        maxZoom: 19,
        bounds: limitesBrasil,
        attribution: '&copy; OpenStreetMap contributors'
      }).addTo(estado.mapa);

      // Recorte: cobre tudo que está fora do Brasil com a cor do painel.
      if (window.BRASIL_MASCARA) {
        var recorte = [window.BRASIL_MASCARA.anel].concat(window.BRASIL_MASCARA.furos);
        L.polygon(recorte, {
          stroke: false, fillColor: "#e8eef6", fillOpacity: 1,
          interactive: false, className: "recorte-brasil"
        }).addTo(estado.mapa);

        // Contorno do país, para dar definição à silhueta.
        window.BRASIL_MASCARA.furos.forEach(function (anel) {
          L.polygon(anel, {
            stroke: true, color: "#b8c6d9", weight: 1, opacity: 1,
            fill: false, interactive: false
          }).addTo(estado.mapa);
        });
      }

      estado.camada = L.layerGroup().addTo(estado.mapa);

      // O painel muda de tamanho depois do carregamento; sem isso o enquadramento sai errado.
      window.addEventListener("resize", function () {
        if (estado.mapa) estado.mapa.invalidateSize();
      });
    }

    // Minimizado o container tem tamanho zero: invalidateSize forcaria
    // recalculo inutil e pode travar. Fica para quando a tela voltar.
    if (!document.hidden) {
      estado.mapa.invalidateSize();
    }
    estado.camada.clearLayers();

    if (!cidades.length) {
      nota.textContent = "sem localidades no recorte";
      return;
    }

    var limites = [];
    cidades.forEach(function (c) {
      var cor = c.critico > 0 ? CORES.sla["Em risco"] : (c.atencao > 0 ? CORES.sla["Em risco"] : CORES.sla["Dentro do prazo"]);
      var raio = Math.min(5 + Math.sqrt(c.total) * 4.2, 20);

      var marcador = L.circleMarker([c.lat, c.lon], {
        radius: raio, color: cor, weight: 1.8, opacity: 0.95,
        fillColor: cor, fillOpacity: 0.26
      });

      var detalhe = c.wos.map(function (w) { return esc(w); }).join("<br>");
      marcador.bindTooltip(
        "<b>" + esc(c.cidade) + "/" + esc(c.uf) + "</b><br>" +
        c.total + " chamado(s)<br>" +
        (c.critico ? "Críticos: " + c.critico + "<br>" : "") +
        (c.atencao ? "Atenção: " + c.atencao + "<br>" : "") +
        '<span style="color:#94a3b8">' + detalhe + "</span>",
        { direction: "top", sticky: true, opacity: 1, className: "dica-mapa" }
      );

      marcador.on("click", function () {
        estado.filtros.cidade = estado.filtros.cidade === c.cidade ? "" : c.cidade;
        atualizar();
      });

      marcador.addTo(estado.camada);
      limites.push([c.lat, c.lon]);
    });

    var limitesBrasil = L.latLngBounds([-33.9, -74.0], [5.4, -34.6]);
    if (window.BRASIL_MASCARA && window.BRASIL_MASCARA.limites) {
      limitesBrasil = L.latLngBounds(window.BRASIL_MASCARA.limites[0], window.BRASIL_MASCARA.limites[1]);
    }

    if (!estado.filtros.estado) {
      // Sem estado selecionado: enquadra o Brasil inteiro.
      estado.mapa.fitBounds(limitesBrasil);
    } else if (limites.length === 1) {
      estado.mapa.setView(limites[0], 9);
    } else if (limites.length > 1) {
      estado.mapa.fitBounds(limites, { padding: [34, 34], maxZoom: 9 });
    } else if (CENTROS_UF[estado.filtros.estado]) {
      estado.mapa.setView(CENTROS_UF[estado.filtros.estado], 6);
    }
  }

  /* -------------------------------------------------------------- tabela */
  function renderTabela(lista) {
    var corpo = document.querySelector("#tabela tbody");
    var ordenado = lista.slice().sort(function (a, b) {
      return (b.horas_distribuicao || 0) - (a.horas_distribuicao || 0);
    });
    var topo = ordenado.slice(0, 60);

    $("tabela-nota").textContent = topo.length + " de " + lista.length + " chamados";

    if (!topo.length) {
      corpo.innerHTML = '<tr><td colspan="9" class="vazio">Nenhum chamado com os filtros atuais</td></tr>';
      return;
    }

    corpo.innerHTML = topo.map(function (r) {
      var clsStatus = r.status === "Em Andamento" ? "andamento"
                    : r.status === "Designado" ? "designado" : "outro";
      var clsSla = r.situacao_sla === "Em risco" ? "sla-critico" : "sla-ok";
      var clsLinha = r.situacao_sla === "Em risco" ? "critico" : "";
      var horas = r.horas_distribuicao == null ? "—" : r.horas_distribuicao.toFixed(1) + "h";

      return '<tr class="' + clsLinha + '" data-wo="' + esc(r.wo) + '">' +
        '<td class="wo">' + esc(r.wo) + "</td>" +
        "<td>" + esc(r.estado) + "</td>" +
        "<td>" + esc(r.cidade) + "</td>" +
        '<td><span class="etiqueta ' + clsStatus + '">' + esc(r.status) + "</span></td>" +
        "<td>" + esc(r.designado) + "</td>" +
        "<td>" + esc(r.sumario) + "</td>" +
        '<td class="dir">' + esc(horas) + "</td>" +
        '<td><span class="etiqueta ' + clsSla + '">' + esc(r.situacao_sla) + "</span></td>" +
        '<td><button class="os-abrir' + ((r.os || r.subcontratada) ? " preenchido" : "") +
          '" type="button" data-wo="' + esc(r.wo) + '">OS</button></td>' +
        "</tr>";
    }).join("");

    Array.prototype.forEach.call(corpo.querySelectorAll(".os-abrir"), function (botao) {
      botao.addEventListener("click", function () {
        abrirGaveta(botao.getAttribute("data-wo"));
      });
    });
  }

  /* ------------------------------------------- gestao presencial (OS) --- */
  var STATUS_OS = ["Aguardando encaminhamento", "Encaminhado à subcontratada",
                   "Aguardando OS", "Aguardando agendamento", "Agendado",
                   "Em atendimento", "Agendamento vencido", "Finalizado"];

  function horasEntre(iso) {
    if (!iso) return null;
    var t = Date.parse(iso);
    if (isNaN(t)) return null;
    return (Date.now() - t) / 3600000;
  }

  function duracao(horas) {
    if (horas == null) return "—";
    var sinal = horas < 0 ? "-" : "";
    var h = Math.abs(horas);
    var dias = Math.floor(h / 24);
    var resto = Math.floor(h % 24);
    var min = Math.floor((h * 60) % 60);
    if (dias > 0) return sinal + dias + "d " + resto + "h " + min + "min";
    return sinal + resto + "h " + min + "min";
  }

  function renderOs(lista) {
    var indicadores = $("os-indicadores");
    if (!indicadores) { return; }

    var comOs = lista.filter(function (r) { return r.subcontratada || r.os; });

    var contagem = {};
    STATUS_OS.forEach(function (s) { contagem[s] = 0; });
    lista.forEach(function (r) {
      var s = r.status_presencial || "Aguardando encaminhamento";
      contagem[s] = (contagem[s] || 0) + 1;
    });

    var porSub = {};
    lista.forEach(function (r) {
      var nome = r.subcontratada || "Sem subcontratada";
      porSub[nome] = (porSub[nome] || 0) + 1;
    });

    var cartoes = [
      ["Aguardando OS", contagem["Aguardando OS"] || 0],
      ["Sem agendamento", (contagem["Aguardando agendamento"] || 0) + (contagem["Aguardando encaminhamento"] || 0)],
      ["Agendados", contagem["Agendado"] || 0],
      ["Em atendimento", contagem["Em atendimento"] || 0],
      ["Agendamento vencido", contagem["Agendamento vencido"] || 0],
      ["Finalizados", contagem["Finalizado"] || 0]
    ];
    var html = cartoes.map(function (c) {
      return '<li><span>' + esc(c[0]) + "</span><strong>" + c[1] + "</strong></li>";
    }).join("");
    Object.keys(porSub).forEach(function (nome) {
      html += '<li class="sub"><span>' + esc(nome) + "</span><strong>" + porSub[nome] + "</strong></li>";
    });
    indicadores.innerHTML = html;

  }

  /* ------------------------------------------------------- OS do chamado */
  var gavetaWo = null;

  function abrirGaveta(wo) {
    var r = (estado.registros || []).filter(function (x) { return x.wo === wo; })[0];
    if (!r) { return; }
    gavetaWo = wo;

    $("gaveta-wo").textContent = r.wo;
    $("gaveta-local").textContent = (r.cidade || "—") + "/" + (r.uf || "—") +
      " · " + (r.designado || "sem designado");
    $("gaveta-status").textContent = r.status_presencial || "Aguardando encaminhamento";

    $("g-sub").value = r.subcontratada || "";
    $("g-os").value = r.os || "";
    $("g-data").value = r.data_agendamento || "";
    $("g-hora").value = r.hora_agendamento || "";
    $("g-obs").value = r.observacoes || "";

    $("g-status").innerHTML = STATUS_OS.map(function (s) {
      return '<option value="' + esc(s) + '">' + esc(s) + "</option>";
    }).join("");
    $("g-status").value = r.status_presencial || STATUS_OS[0];

    var encaminhado = horasEntre(r.encaminhado_em);
    $("g-encaminhado").textContent = encaminhado == null ? "—" : duracao(encaminhado);

    var ate = null;
    if (r.data_agendamento) {
      var alvo = Date.parse(r.data_agendamento + "T" + (r.hora_agendamento || "00:00") + ":00");
      if (!isNaN(alvo)) { ate = (alvo - Date.now()) / 3600000; }
    }
    var elAte = $("g-ate");
    elAte.textContent = ate == null ? "—" : duracao(ate);
    elAte.classList.toggle("prazo-risco", ate != null && ate < 0);

    $("g-registro").textContent = r.atualizado_em
      ? "Último registro: " + r.atualizado_em.replace("T", " às ").slice(0, 16)
      : "Sem registro de OS para este chamado";

    $("gaveta").hidden = false;
  }

  function fecharGaveta() {
    $("gaveta").hidden = true;
    gavetaWo = null;
  }

  function salvarGaveta() {
    if (!gavetaWo) { return; }
    var botao = $("g-salvar");
    botao.disabled = true;
    botao.textContent = "Salvando";

    fetch("/api/os", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        wo: gavetaWo,
        os: $("g-os").value,
        data_agendamento: $("g-data").value,
        hora_agendamento: $("g-hora").value,
        subcontratada: $("g-sub").value,
        status: $("g-status").value,
        observacoes: $("g-obs").value
      })
    })
      .then(function (r) {
        if (r.status === 401) {
          botao.textContent = "Sessão expirada";
          setTimeout(function () { window.location.href = "/login"; }, 1200);
          return null;
        }
        if (!r.ok) {
          botao.textContent = "Erro " + r.status;
          setTimeout(function () {
            botao.disabled = false;
            botao.textContent = "Salvar";
          }, 2200);
          return null;
        }
        return r.json();
      })
      .then(function (json) {
        if (!json) { return; }
        botao.textContent = json.ok ? "Salvo" : "Erro";
        botao.classList.toggle("ok", !!json.ok);
        if (json.ok) {
          var woSalvo = gavetaWo;
          carregar(false).then(function () {
            if (woSalvo && gavetaWo === woSalvo) { abrirGaveta(woSalvo); }
          });
        }
        setTimeout(function () {
          botao.disabled = false;
          botao.textContent = "Salvar";
        }, 1600);
      })
      .catch(function () {
        botao.textContent = "Erro";
        setTimeout(function () {
          botao.disabled = false;
          botao.textContent = "Salvar";
        }, 1600);
      });
  }

  /* ------------------------------------------------- designado: carga e SLA */
  function renderDesignados(lista) {
    var el = $("barras-designado");
    var nota = $("designado-nota");
    var mapa = new Map();

    lista.forEach(function (r) {
      var nome = r.designado || "Não informado";
      var item = mapa.get(nome) || { nome: nome, total: 0, criticos: 0, atencao: 0 };
      item.total++;
      if (r.situacao_sla === "Em risco") item.criticos++;
      else if (r.situacao_sla === "Em risco") item.atencao++;
      mapa.set(nome, item);
    });

    var dados = Array.from(mapa.values())
      .sort(function (a, b) {
        return b.criticos - a.criticos || b.total - a.total || a.nome.localeCompare(b.nome, "pt-BR");
      })
      .slice(0, 6);

    if (!dados.length) {
      el.innerHTML = '<li class="vazio">Sem dados</li>';
      nota.textContent = "";
      return;
    }

    var max = dados[0].total || 1;
    var ativo = estado.filtros.designado;

    el.innerHTML = dados.map(function (d, i) {
      var cor = corBarra(i);
      var sel = ativo && ativo === d.nome ? " ativo" : "";
      var largura = Math.max((d.total / max) * 100, 4);
      var fatiaCritica = d.total ? (d.criticos / d.total) * 100 : 0;
      var detalhe = d.criticos
        ? d.criticos + " crítico" + (d.criticos > 1 ? "s" : "")
        : d.atencao ? d.atencao + " em atenção" : "sem crítico";

      return '<li class="' + (sel + (d.criticos ? " critico" : "")).trim() + '" data-campo="designado" data-valor="' + esc(d.nome) + '">' +
        '<div class="rotulo"><span class="nome"><span class="posicao">' + (i + 1) + "</span>" +
        esc(d.nome) + "</span>" +
        '<span class="num">' + nf.format(d.total) + "</span></div>" +
        '<div class="trilho"><i style="width:' + largura + "%;background:" + cor + '"></i>' +
        (d.criticos
          ? '<b class="fatia-critica" style="width:' + (largura * fatiaCritica / 100) + '%"></b>'
          : "") +
        "</div>" +
        '<div class="detalhe">' + esc(detalhe) + "</div></li>";
    }).join("");

    var totalCriticos = dados.reduce(function (a, d) { return a + d.criticos; }, 0);
    nota.textContent = totalCriticos
      ? nf.format(totalCriticos) + " em risco no topo"
      : "sem chamados em risco no topo";
  }

  /* -------------------------------------------------- envelhecimento (horas) */
  var FAIXAS_HORAS = [
    { rotulo: "Até 8h", min: 0, max: 8, cor: "#22c55e" },
    { rotulo: "8h a 16h", min: 8, max: 16, cor: "#f59e0b" },
    { rotulo: "16h a 24h", min: 16, max: 24, cor: "#ef4444" },
    { rotulo: "24h a 48h", min: 24, max: 48, cor: "#b91c1c" },
    { rotulo: "48h ou mais", min: 48, max: Infinity, cor: "#7f1d1d" }
  ];

  function renderFaixasHoras(lista) {
    var el = $("faixas-horas");
    var nota = $("faixas-nota");
    if (!el) { return; }
    var contagem = FAIXAS_HORAS.map(function () { return 0; });
    var semTempo = 0;

    lista.forEach(function (r) {
      if (typeof r.horas !== "number") { semTempo++; return; }
      for (var i = 0; i < FAIXAS_HORAS.length; i++) {
        var f = FAIXAS_HORAS[i];
        if (r.horas >= f.min && r.horas < f.max) { contagem[i]++; return; }
      }
      contagem[contagem.length - 1]++;
    });

    var total = lista.length;
    var max = Math.max.apply(null, contagem.concat([1]));

    el.innerHTML = FAIXAS_HORAS.map(function (f, i) {
      var valor = contagem[i];
      return "<li>" +
        '<div class="rotulo"><span class="nome">' + esc(f.rotulo) + "</span>" +
        '<span class="num">' + nf.format(valor) + "</span></div>" +
        '<div class="trilho"><i style="width:' + Math.max((valor / max) * 100, valor ? 4 : 0) +
        "%;background:" + f.cor + '"></i></div>' +
        '<div class="detalhe">' + pct(valor, total) + "% do recorte</div></li>";
    }).join("");

    nota.textContent = semTempo
      ? nf.format(semTempo) + " sem tempo informado"
      : nf.format(total) + " com tempo";
  }

  /* ------------------------------------------------- alerta de crítico novo */
  function renderAlerta() {
    var el = $("alerta-critico");
    var d = estado.delta;

    if (!d || !d.novosCriticos.length) {
      el.hidden = true;
      el.textContent = "";
      return;
    }

    var lista = d.novosCriticos.slice(0, 5).map(function (r) {
      return r.wo + (r.uf ? " (" + r.uf + ")" : "");
    }).join(", ");
    var resto = d.novosCriticos.length - 5;

    el.hidden = false;
    el.textContent = nf.format(d.novosCriticos.length) +
      (d.novosCriticos.length > 1 ? " chamados entraram" : " chamado entrou") +
      " em risco nesta leitura: " + lista + (resto > 0 ? " e mais " + resto : "");
  }

  /* ------------------------------------------------------------ orquestra */
  function atualizar() {
    var lista = filtrar();

    renderKpis(lista);
    renderStatus(lista);
    renderSla(lista);
    renderFaixasHoras(lista);
    renderBarras($("barras-estado"), agrupar(lista, "estado"), "estado", 8);
    renderDesignados(lista);
    renderMapa(lista);
    renderTabela(lista);
    renderOs(lista);
    renderAlerta();

    document.querySelectorAll(".modo").forEach(function (b) {
      b.classList.toggle("ativo", b.dataset.modalidade === estado.filtros.modalidade);
    });
  }

  /* --------------------------------------------------------------- dados */
  var carregando = false;
  var inicioCarga = 0;
  var pendenteRender = false;

  function carregar(primeira) {
    if (carregando && Date.now() - inicioCarga < 20000) { return Promise.resolve(); }
    carregando = true;
    inicioCarga = Date.now();
    var ctl = (typeof AbortController !== "undefined") ? new AbortController() : null;
    var corte = setTimeout(function () { if (ctl) { ctl.abort(); } }, 15000);
    return fetch("/api/dados", { cache: "no-store", signal: ctl ? ctl.signal : undefined })
      .then(function (r) { return r.json(); })
      .then(function (json) {
        var mudou = json.meta.lido_em !== estado.meta.lido_em;
        estado.registros = json.registros || [];
        estado.meta = json.meta || {};
        calcularDelta(estado.registros);

        if (primeira || !estado.carregado) {
          montarOpcoes();
          estado.carregado = true;
        } else if (mudou) {
          montarOpcoes();
        }

        var aviso = $("aviso");
        if (estado.meta.erro) {
          aviso.hidden = false;
          aviso.textContent = estado.meta.erro;
        } else {
          aviso.hidden = true;
        }

        // Minimizado: guarda para desenhar de uma vez quando voltar,
        // em vez de empilhar renderizacoes que o navegador nao pinta.
        if (document.hidden) {
          pendenteRender = true;
        } else {
          atualizar();
        }
        marcarAtualizacao();
      })
      .catch(function () {
        var aviso = $("aviso");
        aviso.hidden = false;
        aviso.textContent = "Falha de comunicação com o servidor. Tentando novamente...";
      })
      .then(function () {
        clearTimeout(corte);
        carregando = false;
      });
  }

  var ultimaCarga = Date.now();

  function marcarAtualizacao() {
    ultimaCarga = Date.now();
    var el = $("atualizacao");
    el.classList.add("viva");
    el.textContent = "atualizado agora";
  }

  function tiquetaque() {
    var seg = Math.floor((Date.now() - ultimaCarga) / 1000);
    var el = $("atualizacao");
    if (seg > 3) {
      el.classList.remove("viva");
      if (seg < 120) {
        el.textContent = "atualizado há " + seg + "s";
      } else if (seg < 3600) {
        el.textContent = "atualizado há " + Math.floor(seg / 60) + " min";
      } else {
        el.textContent = "atualizado há " + Math.floor(seg / 3600) + " h";
      }
    }
  }

  function relogio() {
    var agora = new Date();
    $("hora").textContent = agora.toLocaleTimeString("pt-BR", { hour12: false });
    $("data").textContent = agora.toLocaleDateString("pt-BR", {
      weekday: "short", day: "2-digit", month: "long", year: "numeric"
    }).replace(".", "");
  }

  /* --------------------------------------------------------------- eventos */
  function ligarEventos() {
    $("modos").addEventListener("click", function (ev) {
      var botao = ev.target.closest(".modo");
      if (!botao) return;
      estado.filtros.modalidade = botao.dataset.modalidade;
      atualizar();
    });

    var mapaSelects = { "f-estado": "estado", "f-status": "status", "f-faixa": "faixa",
                        "f-cat1": "cat1", "f-designado": "designado", "f-subcontratada": "subcontratada" };
    Object.keys(mapaSelects).forEach(function (id) {
      $(id).addEventListener("change", function (ev) {
        estado.filtros[mapaSelects[id]] = ev.target.value;
        atualizar();
      });
    });

    var temporizador;
    $("f-busca").addEventListener("input", function (ev) {
      clearTimeout(temporizador);
      var valor = ev.target.value;
      temporizador = setTimeout(function () {
        estado.filtros.busca = valor;
        atualizar();
      }, 180);
    });

    $("limpar").addEventListener("click", function () {
      estado.filtros = { modalidade: "TODOS", estado: "", status: "", faixa: "", cat1: "",
                         designado: "", cidade: "", busca: "" };
      ["f-estado", "f-status", "f-faixa", "f-cat1", "f-designado", "f-subcontratada", "f-busca"].forEach(function (id) {
        $(id).value = "";
      });
      atualizar();
    });

    // filtros cruzados nos painéis
    document.querySelector(".grade").addEventListener("click", function (ev) {
      var alvo = ev.target.closest("[data-campo]");
      if (alvo) {
        var campo = alvo.dataset.campo;
        var valor = alvo.dataset.valor;
        estado.filtros[campo] = estado.filtros[campo] === valor ? "" : valor;
        var select = { estado: "f-estado", cat1: "f-cat1", designado: "f-designado" }[campo];
        if (select) $(select).value = estado.filtros[campo];
        atualizar();
        return;
      }

      var itemStatus = ev.target.closest("[data-status]");
      if (itemStatus) {
        var s = itemStatus.dataset.status;
        estado.filtros.status = estado.filtros.status === s ? "" : s;
        $("f-status").value = estado.filtros.status;
        atualizar();
        return;
      }

      var itemFaixa = ev.target.closest("[data-faixa]");
      if (itemFaixa && itemFaixa.dataset.faixa) {
        var f = itemFaixa.dataset.faixa;
        estado.filtros.faixa = estado.filtros.faixa === f ? "" : f;
        $("f-faixa").value = estado.filtros.faixa;
        atualizar();
      }
    });

    $("tela-cheia").addEventListener("click", function () {
      if (document.fullscreenElement) {
        document.exitFullscreen();
      } else if (document.documentElement.requestFullscreen) {
        document.documentElement.requestFullscreen();
      }
    });

    document.addEventListener("keydown", function (ev) {
      if (ev.key === "f" || ev.key === "F") $("tela-cheia").click();
      if (ev.key === "Escape" && document.fullscreenElement) document.exitFullscreen();
    });

    window.addEventListener("resize", function () {
      if (estado.mapa) estado.mapa.invalidateSize();
    });

    tentarTelaCheia();
  }

  /* ------------------------------------------------------- tela cheia --- */
  // O navegador so libera tela cheia depois de uma interacao do usuario.
  // Tentamos ao abrir e, se recusar, na primeira tecla ou clique.
  function tentarTelaCheia() {
    if (document.fullscreenElement || !document.documentElement.requestFullscreen) return;

    var pedir = function () {
      if (document.fullscreenElement) return;
      var p = document.documentElement.requestFullscreen();
      if (p && p.catch) p.catch(function () { /* segue sem tela cheia */ });
    };

    pedir();

    var umaVez = function () {
      pedir();
      document.removeEventListener("click", umaVez);
      document.removeEventListener("keydown", umaVez);
    };
    document.addEventListener("click", umaVez);
    document.addEventListener("keydown", umaVez);
  }

  /* ------------------------------------------------------ faixa de acesso */
  function ligarFaixaAcesso() {
    var link = $("link-rede");
    var botao = $("copiar-link");
    if (!link) return;

    function aplicar(url) {
      link.textContent = url;
      link.href = url;
      link.dataset.url = url;
    }

    fetch("/api/endereco", { cache: "no-store" })
      .then(function (r) { return r.json(); })
      .then(function (json) { aplicar(json.url || (window.location.origin + "/")); })
      .catch(function () { aplicar(window.location.origin + "/"); });

    if (!botao) return;

    botao.addEventListener("click", function () {
      var url = link.dataset.url || link.textContent;
      var pronto = function () {
        botao.textContent = "Copiado";
        botao.classList.add("ok");
        setTimeout(function () {
          botao.textContent = "Copiar";
          botao.classList.remove("ok");
        }, 1600);
      };
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(url).then(pronto, function () { copiarAntigo(url, pronto); });
      } else {
        copiarAntigo(url, pronto);
      }
    });
  }

  function copiarAntigo(texto, pronto) {
    var area = document.createElement("textarea");
    area.value = texto;
    area.setAttribute("readonly", "");
    area.style.position = "fixed";
    area.style.opacity = "0";
    document.body.appendChild(area);
    area.select();
    try { document.execCommand("copy"); pronto(); } catch (e) { /* sem permissao */ }
    document.body.removeChild(area);
  }

  /* ----------------------------------------------------------------- boot */
  function iniciar() {
    var intervalo = parseInt(document.body.dataset.intervalo || "30", 10) * 1000;

    relogio();
    var ultimaTentativa = Date.now();
    function pulso() {
      // Minimizado: nao escreve no DOM (o navegador nao pinta e a fila
      // acumula, travando na volta). So mantem a busca de dados.
      if (document.hidden) {
        if (Date.now() - ultimaTentativa >= intervalo) {
          ultimaTentativa = Date.now();
          carregar(false);
        }
        return;
      }
      relogio();
      tiquetaque();
      if (Date.now() - ultimaTentativa >= intervalo) {
        ultimaTentativa = Date.now();
        carregar(false);
      }
    }

    /* Worker: timers de workers nao sao suspensos quando a aba fica oculta/minimizada */
    var worker = null;
    try {
      var src = "setInterval(function(){postMessage(1);},1000);";
      worker = new Worker(URL.createObjectURL(new Blob([src], { type: "text/javascript" })));
      worker.onmessage = pulso;
    } catch (e) { worker = null; }
    if (!worker) { setInterval(pulso, 1000); }

    function voltou() {
      ultimaTentativa = Date.now();
      relogio();
      if (pendenteRender) {
        pendenteRender = false;
        atualizar();
      }
      tiquetaque();
      if (Date.now() - ultimaCarga > 5000) { carregar(false); }
    }
    document.addEventListener("visibilitychange", function () {
      if (!document.hidden) { voltou(); }
    });
    window.addEventListener("focus", voltou);
    window.addEventListener("pageshow", voltou);

    $("gaveta-fechar").addEventListener("click", fecharGaveta);
    $("g-salvar").addEventListener("click", salvarGaveta);
    document.addEventListener("keydown", function (ev) {
      if (ev.key === "Escape" && !$("gaveta").hidden) { fecharGaveta(); }
    });

    ligarEventos();
    ligarFaixaAcesso();
    carregar(true);

  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", iniciar);
  } else {
    iniciar();
  }
})();
