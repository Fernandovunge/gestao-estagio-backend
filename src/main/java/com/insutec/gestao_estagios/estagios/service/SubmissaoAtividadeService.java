package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.TarefaResponse;
import com.insutec.gestao_estagios.estagios.dto.AtividadeDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.HistoricoAtividadeResponse;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.dto.SubmissaoResponse;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.SubmissaoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeSubmetida;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.estagios.repository.HistoricoAtividadeRepository;
import com.insutec.gestao_estagios.estagios.repository.SubmissaoAtividadeRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Entrega de uma atividade pelo estagiário (spec 2026-11-15): até às 23:59 do dia do prazo (Luanda),
 * com descrição e até 3 anexos. Uma entrega nunca é alterada; não há rota para isso.
 */
@Service
public class SubmissaoAtividadeService {

    static final String NAO_ENCONTRADA = "Atividade não encontrada.";
    static final int MAX_ANEXOS = 3;

    private final AtividadeRepository atividades;
    private final SubmissaoAtividadeRepository submissoes;
    private final HistoricoAtividadeRepository historicoRepository;
    private final HistoricoAtividades historico;
    private final AcessoEstagio acesso;
    private final ArmazenamentoFicheiros armazenamento;
    private final UsuarioAtual usuarioAtual;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public SubmissaoAtividadeService(AtividadeRepository atividades, SubmissaoAtividadeRepository submissoes,
                                     HistoricoAtividadeRepository historicoRepository, HistoricoAtividades historico,
                                     AcessoEstagio acesso, ArmazenamentoFicheiros armazenamento,
                                     UsuarioAtual usuarioAtual, ApplicationEventPublisher eventos, Clock relogio) {
        this.atividades = atividades;
        this.submissoes = submissoes;
        this.historicoRepository = historicoRepository;
        this.historico = historico;
        this.acesso = acesso;
        this.armazenamento = armazenamento;
        this.usuarioAtual = usuarioAtual;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    @Transactional
    public AtividadeDetalheResponse submeter(Long atividadeId, String descricao, List<MultipartFile> anexos,
                                             Authentication autor) {
        Atividade a = atividades.findById(atividadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADA));
        // Sem bloquear a linha do estágio: a escrita dos anexos pode demorar e o @Version da atividade
        // já resolve duas entregas em simultâneo (a segunda dá 409).
        Estagio e = a.getEstagio();
        if (!acesso.ehEstudante(e, autor) || AcessoEstagio.antesDoInicio(e)) {
            // Antes do início, o plano é interno da empresa: para o estudante, a atividade não existe (spec 2026-11-20).
            throw new RecursoNaoEncontradoException(NAO_ENCONTRADA);
        }
        String texto = descricao == null ? "" : descricao.trim();
        if (texto.length() < 20 || texto.length() > 4000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A descrição deve ter entre 20 e 4000 caracteres.");
        }
        List<MultipartFile> ficheiros = anexos == null ? List.of()
                : anexos.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (ficheiros.size() > MAX_ANEXOS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No máximo 3 anexos.");
        }
        SemAcompanhamento.exigirAcompanhamento(e);
        if (e.getEstado() != EstadoEstagio.EM_CURSO && e.getEstado() != EstadoEstagio.CONCLUIDO) {
            throw new RegraNegocioException("O estágio não está em curso.");
        }
        if (!EstadoAtividade.ABERTOS.contains(a.getEstado())) {
            throw new RegraNegocioException("Esta atividade não está à espera de entrega.");
        }
        boolean novaVersao = a.getEstado() == EstadoAtividade.EM_CORRECAO;
        Instant agora = Instant.now(relogio);
        if (LocalDate.ofInstant(agora, RegrasVaga.LUANDA).isAfter(a.getPrazo())) {
            throw new RegraNegocioException("O prazo para submeter esta atividade terminou.");
        }
        Usuario quem = usuarioAtual.usuario(autor);
        SubmissaoAtividade s = new SubmissaoAtividade();
        s.setAtividade(a);
        s.setNumero(a.getSubmissoes().size() + 1);
        s.setDescricao(texto);
        s.setSubmetidaEm(agora);
        for (MultipartFile f : ficheiros) {
            s.getAnexos().add(armazenamento.guardarProva(f, "atividades", quem));
        }
        a.getSubmissoes().add(s);
        a.setEstado(EstadoAtividade.SUBMETIDA);
        atividades.saveAndFlush(a);
        historico.registar(a, novaVersao ? "NOVA_VERSAO" : "SUBMETIDA", quem,
                s.getAnexos().isEmpty() ? null : s.getAnexos().size() + " anexo(s)");
        eventos.publishEvent(new AtividadeSubmetida(a.getId(), quem.getId()));
        return detalhe(a);
    }

    @Transactional(readOnly = true)
    public AtividadeDetalheResponse obter(Long atividadeId, Authentication autor) {
        return detalhe(paraLeitura(atividadeId, autor));
    }

    /** O ficheiro de um anexo, só para quem pode ver a atividade. */
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> anexo(Long ficheiroId, Authentication autor) {
        SubmissaoAtividade s = submissoes.doAnexo(ficheiroId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Anexo não encontrado."));
        try {
            Estagio e = acesso.paraLeitura(s.getAtividade().getEstagio().getId(), autor);
            if (acesso.planoOcultoAoEstudante(e, autor)) {
                throw new RecursoNaoEncontradoException("Anexo não encontrado.");
            }
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException("Anexo não encontrado.");
        }
        Ficheiro f = s.getAnexos().stream().filter(x -> x.getId().equals(ficheiroId)).findFirst().orElseThrow();
        return RespostaFicheiro.documento(f, armazenamento.ler(f));
    }

    /** A atividade, se quem pede vê o estágio; senão 404 com a mensagem da atividade. */
    Atividade paraLeitura(Long atividadeId, Authentication autor) {
        Atividade a = atividades.findById(atividadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADA));
        try {
            Estagio e = acesso.paraLeitura(a.getEstagio().getId(), autor);
            // Antes de formalizado, o plano é interno da empresa: para o estagiário a atividade "não existe".
            if (acesso.planoOcultoAoEstudante(e, autor)) {
                throw new RecursoNaoEncontradoException(NAO_ENCONTRADA);
            }
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException(NAO_ENCONTRADA);
        }
        return a;
    }

    AtividadeDetalheResponse detalhe(Atividade a) {
        var u = a.getEstagio().getEstudante().getUsuario();
        return new AtividadeDetalheResponse(
                AtividadeMapper.paraResponse(a),
                u == null ? null : new Ref(a.getEstagio().getEstudante().getId(), u.getNomeCompleto()),
                a.getSubmissoes().stream().map(SubmissaoAtividadeService::paraResponse).toList(),
                historicoRepository.findByAtividade_IdOrderByCriadoEmAscIdAsc(a.getId()).stream()
                        .map(h -> new HistoricoAtividadeResponse(h.getEvento(), Ref.de(h.getAutor()), h.getDetalhe(),
                                h.getCriadoEm()))
                        .toList(),
                a.getTarefas().stream().map(t -> new TarefaResponse(t.getId(), t.getOrdem(), t.getTitulo(), t.isFeita(),
                        t.getFeitaEm())).toList());
    }

    private static SubmissaoResponse paraResponse(SubmissaoAtividade s) {
        return new SubmissaoResponse(s.getNumero(), s.getDescricao(), s.getSubmetidaEm(),
                s.getAnexos().stream().map(f -> new SubmissaoResponse.Anexo(f.getId(), f.getNomeOriginal(),
                        f.getTipoConteudo(), f.getTamanhoBytes())).toList(),
                s.getDecisao(), s.getComentario(), Ref.de(s.getDecididaPor()), s.getDecididaEm());
    }
}
