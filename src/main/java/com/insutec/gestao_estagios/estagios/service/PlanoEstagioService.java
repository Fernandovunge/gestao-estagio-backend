package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.service.CompetenciaService;
import com.insutec.gestao_estagios.cursos.entity.PlanoCurso;
import com.insutec.gestao_estagios.cursos.entity.PlanoCursoModulo;
import com.insutec.gestao_estagios.estagios.dto.AtividadeResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoEstagioRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoEstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoRequest;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.AtividadeFase;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.PlanoEstagio;
import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloAtividade;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloFase;
import com.insutec.gestao_estagios.estagios.eventos.PlanoAlterado;
import com.insutec.gestao_estagios.estagios.repository.AtividadeFaseRepository;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.estagios.repository.PlanoEstagioRepository;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio.PapelPlano;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Plano de atividades de um estágio (specs 2026-11-15 e 2026-11-16). Na preparação é livre; quando o estágio começa
 * o plano fica formalizado e qualquer alteração pede justificação. Só se mexe em atividades ainda não entregues.
 * A empresa (ou o orientador num externo) define o plano; o supervisor só ajusta datas, orientações e responsável.
 */
@Service
public class PlanoEstagioService {

    static final String SO_POR_SUBMETER = "Só é possível alterar atividades ainda não entregues.";
    static final String FORA_DO_PERIODO = "O prazo está fora do período do estágio.";
    static final String PRAZO_PASSADO = "O prazo deve ser hoje ou depois.";
    static final String JUSTIFICACAO = "Indique a justificação da alteração.";
    static final String SUPERVISOR_LIMITADO = "O supervisor só ajusta datas, orientações e responsável.";
    static final String INICIO_PREVISTO = "O início previsto tem de estar entre o início do estágio e o prazo.";
    static final String FASE_DESCONHECIDA = "Fase não encontrada neste plano.";

    private final AcessoEstagio acesso;
    private final AtividadeRepository atividades;
    private final AtividadeFaseRepository fases;
    private final PlanoEstagioRepository planos;
    private final PlanoModeloService modelos;
    private final HistoricoAtividades historico;
    private final HistoricoPlano historicoPlano;
    private final CompetenciaService competencias;
    private final UsuarioAtual usuarioAtual;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public PlanoEstagioService(AcessoEstagio acesso, AtividadeRepository atividades, AtividadeFaseRepository fases,
                               PlanoEstagioRepository planos, PlanoModeloService modelos, HistoricoAtividades historico,
                               HistoricoPlano historicoPlano, CompetenciaService competencias, UsuarioAtual usuarioAtual,
                               ApplicationEventPublisher eventos, Clock relogio) {
        this.acesso = acesso;
        this.atividades = atividades;
        this.fases = fases;
        this.planos = planos;
        this.modelos = modelos;
        this.historico = historico;
        this.historicoPlano = historicoPlano;
        this.competencias = competencias;
        this.usuarioAtual = usuarioAtual;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public List<AtividadeResponse> listar(Long estagioId, Authentication autor) {
        Estagio e = acesso.paraLeitura(estagioId, autor);
        return acesso.planoOcultoAoEstudante(e, autor) ? List.of() : lista(e.getId());
    }

    @Transactional
    public PlanoEstagioResponse obterPlano(Long estagioId, Authentication autor) {
        Estagio e = acesso.paraLeitura(estagioId, autor);
        if (acesso.planoOcultoAoEstudante(e, autor)) {
            return new PlanoEstagioResponse(null, null, null, List.of(), List.of(), List.of(), null, null, List.of());
        }
        return paraResponse(planoDe(e));
    }

    // ---------- Aplicar um Plano Base ----------

    @Transactional
    public List<AtividadeResponse> aplicarModelo(Long estagioId, Long modeloId, Authentication autor) {
        Estagio e = acesso.daEmpresa(estagioId, autor);
        if (e.getEstado() != EstadoEstagio.EM_PREPARACAO) {
            throw new RegraNegocioException("Só é possível aplicar um modelo na preparação.");
        }
        if (e.getDataInicio() == null || e.getDataFim() == null) {
            throw new RegraNegocioException("Defina as datas de início e fim antes de aplicar um modelo.");
        }
        PlanoModelo modelo = modelos.modeloAtivoDaEmpresa(modeloId, autor);
        Usuario quem = usuarioAtual.usuario(autor);
        copiar(e, modelo, quem, "Do modelo «" + modelo.getNome() + "».");
        eventos.publishEvent(new PlanoAlterado(e.getId(), quem.getId()));
        return lista(e.getId());
    }

    /**
     * Decisão 1 da spec 2026-11-16: o Plano Base da vaga aplica-se quando o estágio tem as duas datas, se a empresa
     * ainda não pôs atividades. O chamador garante que é a primeira vez que as datas ficam definidas.
     */
    @Transactional
    public void aplicarPlanoBaseSePossivel(Estagio e, Usuario quem) {
        if (e.getDataInicio() == null || e.getDataFim() == null || e.getVaga() == null) {
            return;
        }
        PlanoModelo modelo = e.getVaga().getPlanoModelo();
        if (modelo == null || !modelo.isAtivo()) {
            return;
        }
        boolean temAtividades = atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()).stream()
                .anyMatch(a -> a.getEstado() != EstadoAtividade.CANCELADA);
        // Nunca substitui trabalho da empresa: nem atividades, nem cabeçalho ou fases já escritos (revisão final).
        boolean temCabecalho = planos.findById(e.getId()).map(p -> p.getObjetivoGeral() != null
                || p.getDepartamento() != null || p.getRegime() != null || !p.getObjetivosEspecificos().isEmpty()
                || !p.getCompetencias().isEmpty()).orElse(false)
                || !fases.findByEstagio_IdOrderByOrdemAsc(e.getId()).isEmpty();
        if (temAtividades || temCabecalho) {
            return;
        }
        copiar(e, modelo, quem, "Do Plano Base «" + modelo.getNome() + "» da vaga.");
        eventos.publishEvent(new PlanoAlterado(e.getId(), quem == null ? null : quem.getId()));
    }

    private void copiar(Estagio e, PlanoModelo modelo, Usuario quem, String detalhe) {
        atividades.apagar(atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()).stream().map(Atividade::getId).toList());
        atividades.flush();
        fases.deleteAll(fases.findByEstagio_IdOrderByOrdemAsc(e.getId()));
        fases.flush();

        PlanoEstagio p = planoDe(e);
        p.setModeloOrigem(modelo);
        p.setDepartamento(modelo.getDepartamento());
        p.setRegime(modelo.getRegime());
        p.setObjetivoGeral(modelo.getObjetivoGeral());
        p.getObjetivosEspecificos().clear();
        p.getObjetivosEspecificos().addAll(modelo.getObjetivosEspecificos());
        p.setCompetencias(new LinkedHashSet<>(modelo.getCompetencias()));

        Map<PlanoModeloFase, AtividadeFase> copias = new HashMap<>();
        for (PlanoModeloFase f : modelo.getFases()) {
            copias.put(f, novaFase(e, f.getOrdem(), f.getNome(), f.getFinalidade()));
        }
        int ordem = 1;
        for (PlanoModeloAtividade m : modelo.getAtividades()) {
            Atividade a = nova(e, ordem++, m.getTitulo(), m.getDescricao(), e.getDataInicio().plusDays(m.getDiaPrazo() - 1L), quem);
            a.setFase(m.getFase() == null ? null : copias.get(m.getFase()));
            a.setCodigo(m.getCodigo() == null ? PlanoModeloService.codigoPorOmissao(a.getOrdem()) : m.getCodigo());
            a.setObjetivo(m.getObjetivo());
            a.setCompetencias(new LinkedHashSet<>(m.getCompetencias()));
            a.setOrientacoes(m.getOrientacoes());
            a.setDataInicioPrevista(m.getDiaInicio() == null ? null : e.getDataInicio().plusDays(m.getDiaInicio() - 1L));
            a.setResponsavel(m.getResponsavel());
            a.setResultadoEsperado(m.getResultadoEsperado());
            a.setCriterioConclusao(m.getCriterioConclusao());
            a.setEvidencia(m.getEvidencia());
            atividades.save(a);
            historico.registar(a, "CRIADA", quem, detalhe);
        }
        historicoPlano.registar(e.getId(), "PLANO_APLICADO", quem, detalhe);
    }

    // ---------- Plano do curso (estágio interno) ----------

    /**
     * Copia o plano do curso para um estágio interno acabado de criar (spec 2026-11-23, secções 2 e 3): cada módulo dá
     * uma fase com as horas; cada atividade, o prazo da janela do módulo (calculado pelo horário). Um módulo sem
     * atividades ganha uma com o nome do módulo, para ter uma entrega.
     */
    @Transactional
    public void copiarPlanoDoCurso(Estagio e, PlanoCurso plano, Usuario quem) {
        var modulos = plano.getModulos();
        var janelas = PrazosPorHoras.modulos(e.getDataInicio(), e.getDiasTrabalho(),
                PrazosPorHoras.horasPorDia(e.getHoraEntrada(), e.getHoraSaida(), e.getPausaMinutos()), java.util.Set.of(),
                modulos.stream().map(PlanoCursoModulo::getHoras).toList());
        String detalhe = "Do plano do curso «" + sigla(plano) + "».";
        int ordem = 1;
        for (int i = 0; i < modulos.size(); i++) {
            PlanoCursoModulo m = modulos.get(i);
            PrazosPorHoras.Janela j = janelas.get(i);
            AtividadeFase fase = novaFase(e, m.getOrdem(), m.getNome(), m.getObjetivo());
            fase.setHoras(m.getHoras());
            List<String[]> itens = m.getAtividades().isEmpty()
                    ? List.<String[]>of(new String[]{m.getNome(), null})
                    : m.getAtividades().stream().map(a -> new String[]{a.getTitulo(), a.getDescricao()}).toList();
            for (String[] item : itens) {
                Atividade a = nova(e, ordem, item[0], item[1], j.prazo(), quem);
                a.setFase(fase);
                a.setCodigo(PlanoModeloService.codigoPorOmissao(ordem));
                a.setDataInicioPrevista(j.inicio());
                a.setPrazoCalculado(true);
                atividades.save(a);
                historico.registar(a, "CRIADA", quem, detalhe);
                ordem++;
            }
        }
        historicoPlano.registar(e.getId(), "PLANO_APLICADO", quem, detalhe);
    }

    private static String sigla(PlanoCurso p) {
        var c = p.getCurso();
        return c.getSigla() == null || c.getSigla().isBlank() ? c.getNome() : c.getSigla();
    }

    // ---------- Formalização ----------

    /** Chamado quando o estágio começa: a partir daqui as alterações ao plano pedem justificação. */
    @Transactional
    public void formalizar(Estagio e) {
        PlanoEstagio p = planoDe(e);
        if (p.getFormalizadoEm() == null) {
            p.setFormalizadoEm(Instant.now(relogio));
            historicoPlano.registar(e.getId(), "FORMALIZADO", null, null);
        }
    }

    /** O plano do estágio; criado na primeira vez (já formalizado se o estágio começou — decisão 4 da spec). */
    PlanoEstagio planoDe(Estagio e) {
        return planos.findById(e.getId()).orElseGet(() -> {
            PlanoEstagio p = new PlanoEstagio();
            p.setEstagio(e);
            if (e.getEstado() != EstadoEstagio.EM_PREPARACAO && e.getDataInicio() != null) {
                p.setFormalizadoEm(e.getDataInicio().atStartOfDay(RegrasVaga.LUANDA).toInstant());
            }
            return planos.save(p);
        });
    }

    // ---------- Cabeçalho: enquadramento, objetivos, competências e fases ----------

    @Transactional
    public PlanoEstagioResponse gravarPlano(Long estagioId, PlanoEstagioRequest r, Authentication autor) {
        Estagio e = acesso.doAutorDoPlano(estagioId, autor);
        exigirEmAndamento(e);
        PlanoEstagio p = planoDe(e);
        List<AtividadeFase> atuais = fases.findByEstagio_IdOrderByOrdemAsc(e.getId());
        Map<Long, AtividadeFase> porId = atuais.stream().collect(Collectors.toMap(AtividadeFase::getId, Function.identity()));
        for (PlanoEstagioRequest.Fase f : lista(r.fases())) {
            if (f.id() != null && !porId.containsKey(f.id())) {
                throw new RegraNegocioException(FASE_DESCONHECIDA);
            }
        }
        Set<Competencia> novasCompetencias = competencias(r.competencias());
        boolean mudou = !Objects.equals(p.getDepartamento(), vazioParaNull(r.departamento()))
                || !Objects.equals(p.getRegime(), vazioParaNull(r.regime()))
                || !Objects.equals(p.getObjetivoGeral(), vazioParaNull(r.objetivoGeral()))
                || !p.getObjetivosEspecificos().equals(lista(r.objetivosEspecificos()).stream().map(String::trim).toList())
                || !chaves(nomes(p.getCompetencias())).equals(chaves(nomes(novasCompetencias)))
                || fasesMudam(atuais, lista(r.fases()));
        if (!mudou) {
            return paraResponse(p);
        }
        String justificacao = exigirJustificacao(p, r.justificacao());

        p.setDepartamento(vazioParaNull(r.departamento()));
        p.setRegime(vazioParaNull(r.regime()));
        p.setObjetivoGeral(vazioParaNull(r.objetivoGeral()));
        p.getObjetivosEspecificos().clear();
        lista(r.objetivosEspecificos()).forEach(o -> p.getObjetivosEspecificos().add(o.trim()));
        p.setCompetencias(novasCompetencias);

        Set<Long> mantidas = new HashSet<>();
        int ordem = 1;
        for (PlanoEstagioRequest.Fase f : lista(r.fases())) {
            if (f.id() == null) {
                novaFase(e, ordem++, f.nome().trim(), vazioParaNull(f.finalidade()));
            } else {
                AtividadeFase fase = porId.get(f.id());
                fase.setOrdem(ordem++);
                fase.setNome(f.nome().trim());
                fase.setFinalidade(vazioParaNull(f.finalidade()));
                mantidas.add(fase.getId());
            }
        }
        List<AtividadeFase> apagadas = atuais.stream().filter(f -> !mantidas.contains(f.getId())).toList();
        if (!apagadas.isEmpty()) {
            for (Atividade a : atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId())) {
                if (a.getFase() != null && apagadas.contains(a.getFase())) {
                    a.setFase(null);
                }
            }
            atividades.flush();
            fases.deleteAll(apagadas);
        }
        Usuario quem = usuarioAtual.usuario(autor);
        String detalhe = justificacao == null ? "Enquadramento, objetivos ou fases alterados."
                : justificacao + " (enquadramento, objetivos ou fases)";
        historicoPlano.registar(e.getId(), "PLANO_ALTERADO", quem, detalhe);
        eventos.publishEvent(new PlanoAlterado(e.getId(), quem.getId()));
        fases.flush();
        return paraResponse(p);
    }

    private static boolean fasesMudam(List<AtividadeFase> atuais, List<PlanoEstagioRequest.Fase> pedidas) {
        if (atuais.size() != pedidas.size()) {
            return true;
        }
        for (int i = 0; i < atuais.size(); i++) {
            AtividadeFase a = atuais.get(i);
            PlanoEstagioRequest.Fase f = pedidas.get(i);
            if (!Objects.equals(a.getId(), f.id()) || !a.getNome().equals(f.nome().trim())
                    || !Objects.equals(a.getFinalidade(), vazioParaNull(f.finalidade()))) {
                return true;
            }
        }
        return false;
    }

    // ---------- Atividades ----------

    @Transactional
    public List<AtividadeResponse> gravar(Long estagioId, PlanoRequest r, Authentication autor) {
        Estagio e = acesso.doEditorDoPlano(estagioId, autor);
        PapelPlano papel = acesso.papelNoPlano(e, autor);
        boolean supervisor = papel == PapelPlano.SUPERVISOR;
        boolean preparacao = exigirEmAndamento(e);
        if (e.getDataInicio() == null || e.getDataFim() == null) {
            throw new RegraNegocioException("Defina as datas de início e fim antes de definir o plano.");
        }
        PlanoEstagio plano = planoDe(e);
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        Map<Long, Atividade> existentes = atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()).stream()
                .collect(Collectors.toMap(Atividade::getId, Function.identity()));
        Map<Long, AtividadeFase> fasesDoEstagio = fases.findByEstagio_IdOrderByOrdemAsc(e.getId()).stream()
                .collect(Collectors.toMap(AtividadeFase::getId, Function.identity()));

        // 1) Validar tudo antes de mexer em qualquer coisa.
        Set<Long> pedidos = new HashSet<>();
        Set<String> codigos = new HashSet<>();
        boolean alterou = false;
        for (PlanoRequest.Item i : r.atividades()) {
            Atividade a = null;
            if (i.id() != null) {
                a = existentes.get(i.id());
                if (a == null || !pedidos.add(i.id())) {
                    throw new RegraNegocioException("Atividade não encontrada neste plano.");
                }
            }
            if (a == null && supervisor) {
                throw new RegraNegocioException(SUPERVISOR_LIMITADO);
            }
            boolean muda = a == null || mudou(a, i);
            if (a != null && muda && !EstadoAtividade.ABERTOS.contains(a.getEstado())) {
                throw new RegraNegocioException(SO_POR_SUBMETER);
            }
            if (a != null && muda && supervisor && mudaAlemDoSupervisor(a, i)) {
                throw new RegraNegocioException(SUPERVISOR_LIMITADO);
            }
            alterou |= muda;
            boolean prazoNovo = a == null || !a.getPrazo().equals(i.prazo());
            if (prazoNovo && (i.prazo().isBefore(e.getDataInicio()) || i.prazo().isAfter(e.getDataFim()))) {
                throw new RegraNegocioException(FORA_DO_PERIODO);
            }
            if (!preparacao && prazoNovo && i.prazo().isBefore(hoje)) {
                throw new RegraNegocioException(PRAZO_PASSADO);
            }
            if (i.dataInicioPrevista() != null && (i.dataInicioPrevista().isBefore(e.getDataInicio())
                    || i.dataInicioPrevista().isAfter(i.prazo()))) {
                throw new RegraNegocioException(INICIO_PREVISTO);
            }
            if (i.faseId() != null && !fasesDoEstagio.containsKey(i.faseId())) {
                throw new RegraNegocioException(FASE_DESCONHECIDA);
            }
            String codigo = i.codigo() != null ? i.codigo().trim() : a != null ? a.getCodigo() : null;
            if (codigo != null && !codigos.add(codigo.toUpperCase())) {
                throw new RegraNegocioException("O código «" + codigo + "» repete-se no plano.");
            }
        }
        List<Atividade> retiradas = existentes.values().stream()
                .filter(a -> !pedidos.contains(a.getId()) && a.getEstado() != EstadoAtividade.CANCELADA)
                .toList();
        if (!retiradas.isEmpty()) {
            if (supervisor) {
                throw new RegraNegocioException(SUPERVISOR_LIMITADO);
            }
            if (!preparacao && retiradas.stream().anyMatch(a -> !EstadoAtividade.ABERTOS.contains(a.getEstado()))) {
                throw new RegraNegocioException(SO_POR_SUBMETER);
            }
            alterou = true;
        }
        String justificacao = alterou ? exigirJustificacao(plano, r.motivo()) : null;
        if (!preparacao && !retiradas.isEmpty() && justificacao == null) {
            // Só acontece se o plano não estiver formalizado num estágio em curso (dados antigos): o motivo continua obrigatório.
            throw new RegraNegocioException(JUSTIFICACAO);
        }

        // 2) Aplicar.
        Usuario quem = usuarioAtual.usuario(autor);
        int ordem = 1;
        for (PlanoRequest.Item i : r.atividades()) {
            if (i.id() == null) {
                Atividade a = nova(e, ordem, i.titulo().trim(), vazioParaNull(i.descricao()), i.prazo(), quem);
                preencher(a, i, fasesDoEstagio, codigoLivre(i.codigo(), ordem, codigos));
                atividades.save(a);
                historico.registar(a, "CRIADA", quem, justificacao);
            } else {
                Atividade a = existentes.get(i.id());
                if (mudou(a, i)) {
                    if (!a.getPrazo().equals(i.prazo())) {
                        a.setLembreteEnviado(false);
                        // Mudado à mão: o recálculo pelas horas (estágio interno) deixa de lhe mexer.
                        a.setPrazoCalculado(false);
                    }
                    a.setTitulo(i.titulo().trim());
                    a.setDescricao(vazioParaNull(i.descricao()));
                    a.setPrazo(i.prazo());
                    preencher(a, i, fasesDoEstagio, i.codigo() == null ? a.getCodigo() : i.codigo().trim());
                    historico.registar(a, "ALTERADA", quem, justificacao);
                }
                // O supervisor não reordena: a ordem dele é ignorada.
                if (!supervisor && a.getOrdem() != ordem) {
                    a.setOrdem(ordem);
                }
            }
            ordem++;
        }
        if (preparacao && !retiradas.isEmpty()) {
            atividades.apagar(retiradas.stream().map(Atividade::getId).toList());
        }
        for (Atividade a : retiradas) {
            if (!preparacao) {
                a.setOrdem(ordem++);
                a.setEstado(EstadoAtividade.CANCELADA);
                a.setMotivoCancelamento(justificacao);
                historico.registar(a, "CANCELADA", quem, justificacao);
            }
        }
        atividades.flush();
        if (alterou) {
            eventos.publishEvent(new PlanoAlterado(e.getId(), quem.getId()));
        }
        return lista(e.getId());
    }

    /** Devolve true na preparação; em curso, false; terminado, 422. */
    static boolean exigirEmAndamento(Estagio e) {
        boolean preparacao = e.getEstado() == EstadoEstagio.EM_PREPARACAO;
        if (!preparacao && e.getEstado() != EstadoEstagio.EM_CURSO) {
            throw new RegraNegocioException("O estágio já terminou.");
        }
        return preparacao;
    }

    /** Depois de formalizado, a justificação é obrigatória; antes, é opcional (vai para o histórico se vier). */
    static String exigirJustificacao(PlanoEstagio p, String texto) {
        String j = vazioParaNull(texto);
        if (p.getFormalizadoEm() != null && (j == null || j.length() < 5)) {
            throw new RegraNegocioException(JUSTIFICACAO);
        }
        return j;
    }

    private void preencher(Atividade a, PlanoRequest.Item i, Map<Long, AtividadeFase> fasesDoEstagio, String codigo) {
        a.setFase(i.faseId() == null ? null : fasesDoEstagio.get(i.faseId()));
        a.setCodigo(codigo);
        a.setObjetivo(vazioParaNull(i.objetivo()));
        a.setCompetencias(competencias(i.competencias()));
        a.setOrientacoes(vazioParaNull(i.orientacoes()));
        a.setDataInicioPrevista(i.dataInicioPrevista());
        a.setResponsavel(vazioParaNull(i.responsavel()));
        a.setResultadoEsperado(vazioParaNull(i.resultadoEsperado()));
        a.setCriterioConclusao(vazioParaNull(i.criterioConclusao()));
        a.setEvidencia(vazioParaNull(i.evidencia()));
    }

    /** O código pedido, ou A01, A02… pela ordem, saltando os já usados. */
    private static String codigoLivre(String pedido, int ordem, Set<String> usados) {
        if (pedido != null) {
            return pedido.trim();
        }
        int n = ordem;
        String codigo = PlanoModeloService.codigoPorOmissao(n);
        while (!usados.add(codigo.toUpperCase())) {
            codigo = PlanoModeloService.codigoPorOmissao(++n);
        }
        return codigo;
    }

    private Atividade nova(Estagio e, int ordem, String titulo, String descricao, LocalDate prazo, Usuario quem) {
        Atividade a = new Atividade();
        a.setEstagio(e);
        a.setOrdem(ordem);
        a.setTitulo(titulo);
        a.setDescricao(descricao);
        a.setPrazo(prazo);
        a.setEstado(EstadoAtividade.POR_SUBMETER);
        a.setCriadaPor(quem);
        a.setCriadaEm(Instant.now(relogio));
        return a;
    }

    private AtividadeFase novaFase(Estagio e, int ordem, String nome, String finalidade) {
        AtividadeFase f = new AtividadeFase();
        f.setEstagio(e);
        f.setOrdem(ordem);
        f.setNome(nome);
        f.setFinalidade(finalidade);
        return fases.save(f);
    }

    private boolean mudou(Atividade a, PlanoRequest.Item i) {
        return !a.getTitulo().equals(i.titulo().trim())
                || !Objects.equals(a.getDescricao(), vazioParaNull(i.descricao()))
                || !a.getPrazo().equals(i.prazo())
                || !Objects.equals(a.getFase() == null ? null : a.getFase().getId(), i.faseId())
                || (i.codigo() != null && !Objects.equals(a.getCodigo(), i.codigo().trim()))
                || !Objects.equals(a.getObjetivo(), vazioParaNull(i.objetivo()))
                || !chaves(nomes(a.getCompetencias())).equals(chaves(lista(i.competencias())))
                || !Objects.equals(a.getOrientacoes(), vazioParaNull(i.orientacoes()))
                || !Objects.equals(a.getDataInicioPrevista(), i.dataInicioPrevista())
                || !Objects.equals(a.getResponsavel(), vazioParaNull(i.responsavel()))
                || !Objects.equals(a.getResultadoEsperado(), vazioParaNull(i.resultadoEsperado()))
                || !Objects.equals(a.getCriterioConclusao(), vazioParaNull(i.criterioConclusao()))
                || !Objects.equals(a.getEvidencia(), vazioParaNull(i.evidencia()));
    }

    /** Muda algo além das datas, orientações e responsável? */
    private boolean mudaAlemDoSupervisor(Atividade a, PlanoRequest.Item i) {
        PlanoRequest.Item soPermitido = new PlanoRequest.Item(a.getId(), i.titulo(), i.descricao(), a.getPrazo(),
                i.faseId(), i.codigo(), i.objetivo(), i.competencias(), a.getOrientacoes(), a.getDataInicioPrevista(),
                a.getResponsavel(), i.resultadoEsperado(), i.criterioConclusao(), i.evidencia());
        return mudou(a, soPermitido);
    }

    private Set<Competencia> competencias(List<String> nomes) {
        Set<Competencia> lista = new LinkedHashSet<>();
        lista(nomes).forEach(n -> lista.add(competencias.obterOuCriar(n.trim())));
        return lista;
    }

    private static List<String> nomes(Set<Competencia> lista) {
        return lista.stream().map(Competencia::getNome).toList();
    }

    /**
     * Competências comparadas como o catálogo as compara (sem ordem, maiúsculas, acentos nem espaços a mais):
     * "java" e "Java" são a mesma (revisão final I1/I3).
     */
    static Set<String> chaves(java.util.Collection<String> nomes) {
        return nomes.stream().map(com.insutec.gestao_estagios.competencias.NormalizadorCompetencia::chave)
                .collect(Collectors.toSet());
    }

    private static <T> List<T> lista(List<T> l) {
        return l == null ? List.of() : l;
    }

    private static String vazioParaNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private List<AtividadeResponse> lista(Long estagioId) {
        return atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(estagioId).stream()
                .map(AtividadeMapper::paraResponse).toList();
    }

    private PlanoEstagioResponse paraResponse(PlanoEstagio p) {
        Long id = p.getEstagioId() != null ? p.getEstagioId() : p.getEstagio().getId();
        return new PlanoEstagioResponse(p.getDepartamento(), p.getRegime(), p.getObjetivoGeral(),
                new ArrayList<>(p.getObjetivosEspecificos()), nomes(p.getCompetencias()),
                fases.findByEstagio_IdOrderByOrdemAsc(id).stream()
                        .map(f -> new PlanoEstagioResponse.Fase(f.getId(), f.getOrdem(), f.getNome(), f.getFinalidade(), f.getHoras()))
                        .toList(),
                p.getFormalizadoEm(), p.getModeloOrigem() == null ? null : p.getModeloOrigem().getId(),
                historicoPlano.listar(id));
    }
}
