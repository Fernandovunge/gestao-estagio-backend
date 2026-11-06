package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import com.insutec.gestao_estagios.vagas.eventos.VagaAlterada;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

import static com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao.VAGA_ALTERADA;

/** Avisa os candidatos ativos de uma vaga quando ela tem alterações críticas (Fase 4 C). */
@Component
public class AvisosVagas extends OuvinteAvisos {

    private static final List<EstadoCandidatura> ATIVAS =
            List.of(EstadoCandidatura.SUBMETIDA, EstadoCandidatura.EM_ENTREVISTA, EstadoCandidatura.APROVADA);

    private final VagaRepository vagas;
    private final CandidaturaRepository candidaturas;
    private final NotificacaoService notificacoes;

    public AvisosVagas(PlatformTransactionManager transacoes, VagaRepository vagas, CandidaturaRepository candidaturas,
                       NotificacaoService notificacoes) {
        super(transacoes);
        this.vagas = vagas;
        this.candidaturas = candidaturas;
        this.notificacoes = notificacoes;
    }

    @TransactionalEventListener
    public void aoAlterar(VagaAlterada e) {
        executar(e, () -> vagas.findById(e.vagaId()).ifPresent(v -> {
            String mensagem = "A vaga «" + v.getTitulo() + "» da " + v.getEmpresa().getNome() + " foi alterada: "
                    + String.join(", ", e.resumo()) + ".";
            List<Aviso> avisos = candidaturas.findByVaga_IdAndEstadoIn(v.getId(), ATIVAS).stream()
                    .map(c -> Aviso.de(c.getEstudante().getUsuario().getId(), VAGA_ALTERADA, "Vaga alterada", mensagem,
                            AvisosCandidaturas.LINK_ESTUDANTE, "vaga:" + v.getId()))
                    .toList();
            if (!avisos.isEmpty()) {
                notificacoes.notificar(avisos, e.autorId());
            }
        }));
    }
}
