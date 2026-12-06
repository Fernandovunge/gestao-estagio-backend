package com.insutec.gestao_estagios.cartas.service;

import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoService;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaRequest;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.entity.CoordenadorCurso;
import com.insutec.gestao_estagios.cartas.entity.EstadoCarta;
import com.insutec.gestao_estagios.cartas.entity.PedidoCarta;
import com.insutec.gestao_estagios.cartas.repository.PedidoCartaRepository;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Os pedidos de carta de estágio até à assinatura (spec 2026-12-06, secção 5): o estudante pede e cancela; a Coordenação
 * de Estágios faz a triagem (escolhe o orientador) ou recusa.
 */
@Service
public class PedidoCartaService {

    static final int MAXIMO_ATIVOS = 5;
    static final Set<EstadoCarta> ATIVOS = EnumSet.of(EstadoCarta.PEDIDA, EstadoCarta.PARA_ASSINATURA);

    private final PedidoCartaRepository repositorio;
    private final EstudanteAtual estudanteAtual;
    private final EstagioRepository estagios;
    private final DocumentacaoService documentacao;
    private final AnoLetivoService anosLetivos;
    private final OrientadorRepository orientadores;
    private final CoordenadorCursoService coordenadores;
    private final ContaService contaService;
    private final UsuarioAtual usuarioAtual;
    private final AvisosCarta avisos;
    private final Clock relogio;

    public PedidoCartaService(PedidoCartaRepository repositorio, EstudanteAtual estudanteAtual, EstagioRepository estagios,
                              DocumentacaoService documentacao, AnoLetivoService anosLetivos, OrientadorRepository orientadores,
                              CoordenadorCursoService coordenadores, ContaService contaService, UsuarioAtual usuarioAtual,
                              AvisosCarta avisos, Clock relogio) {
        this.repositorio = repositorio;
        this.estudanteAtual = estudanteAtual;
        this.estagios = estagios;
        this.documentacao = documentacao;
        this.anosLetivos = anosLetivos;
        this.orientadores = orientadores;
        this.coordenadores = coordenadores;
        this.contaService = contaService;
        this.usuarioAtual = usuarioAtual;
        this.avisos = avisos;
        this.relogio = relogio;
    }

    /** O nome da entidade sem acentos, maiúsculas, espaços nem pontuação: "Unitel, S.A." = "unitel s.a." = "UNÍTEL SA". */
    static String chave(String entidade) {
        return Normalizer.normalize(entidade, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    /** As condições pela ordem da spec (secção 5): a primeira que falhar dá o erro. */
    @Transactional
    public PedidoCartaResponse pedir(PedidoCartaRequest r, Authentication autor) {
        Estudante e = estudanteAtual.obter(autor);
        if (e.getCurso() == null) {
            throw new RegraNegocioException("Defina o seu curso no perfil antes de pedir uma carta.");
        }
        if (estagios.existsByEstudante_IdAndEstadoIn(e.getId(), EnumSet.of(EstadoEstagio.EM_PREPARACAO, EstadoEstagio.EM_CURSO))) {
            throw new RegraNegocioException("Já tem um estágio em curso ou em preparação.");
        }
        SituacaoDocumental doc = documentacao.situacao(e.getId());
        if (!doc.podeCandidatar()) {
            throw new RegraNegocioException("A sua documentação não permite pedir a carta: " + motivo(doc) + ".");
        }
        if (e.getInstituicao() == null || anosLetivos.ativo(e.getInstituicao().getId()).isEmpty()) {
            throw new RegraNegocioException("Não há ano letivo ativo.");
        }
        if (repositorio.countByEstudante_IdAndEstadoIn(e.getId(), ATIVOS) >= MAXIMO_ATIVOS) {
            throw new RegraNegocioException("Atingiu o limite de " + MAXIMO_ATIVOS + " pedidos de carta em curso.");
        }
        String chave = chave(r.entidade());
        if (repositorio.existsByEstudante_IdAndEntidadeChaveAndEstadoIn(e.getId(), chave, ATIVOS)) {
            throw new RegraNegocioException("Já tem um pedido de carta para esta entidade.");
        }
        PedidoCarta p = new PedidoCarta();
        p.setEstudante(e);
        p.setEntidade(r.entidade().trim());
        p.setEntidadeChave(chave);
        p.setDestinatario(r.destinatario().trim());
        p.setNota(r.nota() == null || r.nota().isBlank() ? null : r.nota().trim());
        p.setEstado(EstadoCarta.PEDIDA);
        p.setCriadoEm(relogio.instant());
        p.setAtualizadoEm(relogio.instant());
        repositorio.save(p);
        avisos.pedida(p, e.getId());
        return PedidoCartaResponse.de(p);
    }

    @Transactional(readOnly = true)
    public List<PedidoCartaResponse> minhas(Authentication autor) {
        return repositorio.findByEstudante_IdOrderByCriadoEmDesc(estudanteAtual.obter(autor).getId()).stream()
                .map(PedidoCartaResponse::de).toList();
    }

    @Transactional
    public PedidoCartaResponse cancelar(Long id, Authentication autor) {
        PedidoCarta p = repositorio.findByIdAndEstudante_Id(id, estudanteAtual.obter(autor).getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido de carta não encontrado."));
        if (!ATIVOS.contains(p.getEstado())) {
            throw new RegraNegocioException("Só pode cancelar um pedido que ainda não foi assinado.");
        }
        mudar(p, EstadoCarta.CANCELADA);
        return PedidoCartaResponse.de(p);
    }

    @Transactional(readOnly = true)
    public Page<PedidoCartaResponse> listar(EstadoCarta estado, Pageable pageable, Authentication autor) {
        return repositorio.daInstituicao(contaService.instituicaoDoAutor(autor).getId(), estado, pageable).map(PedidoCartaResponse::de);
    }

    /** A Coordenação de Estágios escolhe o orientador e envia ao coordenador do curso (que tem de ter assinatura). */
    @Transactional
    public PedidoCartaResponse triar(Long id, Long orientadorId, Authentication autor) {
        PedidoCarta p = daInstituicao(id, autor);
        if (p.getEstado() != EstadoCarta.PEDIDA) {
            throw new RegraNegocioException("Este pedido já não está por triar.");
        }
        long inst = p.getEstudante().getInstituicao().getId();
        Orientador o = orientadores.findByIdAndUsuario_Instituicao_Id(orientadorId, inst)
                .filter(x -> Boolean.TRUE.equals(x.getUsuario().getContaAtiva()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Orientador não encontrado."));
        var curso = p.getEstudante().getCurso();
        CoordenadorCurso coordenador = coordenadores.doCurso(curso.getId()).filter(c -> c.getAssinatura() != null)
                .orElseThrow(() -> new RegraNegocioException("O curso " + curso.getNome() + " não tem coordenador com assinatura carregada."));
        p.setOrientador(o);
        p.setMotivo(null);
        p.setTriadoPor(usuarioAtual.usuario(autor));
        p.setTriadoEm(relogio.instant());
        mudar(p, EstadoCarta.PARA_ASSINATURA);
        avisos.paraAssinar(p, coordenador.getId(), usuarioAtual.id(autor));
        return PedidoCartaResponse.de(p);
    }

    @Transactional
    public PedidoCartaResponse recusar(Long id, String motivo, Authentication autor) {
        PedidoCarta p = daInstituicao(id, autor);
        if (p.getEstado() != EstadoCarta.PEDIDA) {
            throw new RegraNegocioException("Este pedido já não está por triar.");
        }
        p.setMotivo(motivo.trim());
        mudar(p, EstadoCarta.RECUSADA);
        avisos.aoEstudante(p, TipoNotificacao.CARTA_RECUSADA, "Carta de estágio recusada",
                "A carta para a " + p.getEntidade() + " foi recusada: " + p.getMotivo(), usuarioAtual.id(autor));
        return PedidoCartaResponse.de(p);
    }

    PedidoCarta daInstituicao(Long id, Authentication autor) {
        return repositorio.findByIdAndEstudante_Instituicao_Id(id, contaService.instituicaoDoAutor(autor).getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido de carta não encontrado."));
    }

    void mudar(PedidoCarta p, EstadoCarta estado) {
        p.setEstado(estado);
        p.setAtualizadoEm(relogio.instant());
    }

    private static String motivo(SituacaoDocumental s) {
        List<String> partes = new ArrayList<>();
        if (!s.obrigatoriosEmFalta().isEmpty()) {
            partes.add("em falta: " + String.join(", ", s.obrigatoriosEmFalta()));
        }
        if (!s.rejeitados().isEmpty()) {
            partes.add("rejeitados: " + String.join(", ", s.rejeitados()));
        }
        return String.join("; ", partes);
    }
}
