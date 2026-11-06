package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

import static com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao.*;

/** Avisos das candidaturas (spec da Fase 6, Parte 2). */
@Component
public class AvisosCandidaturas extends OuvinteAvisos {

    static final String LINK_ESTUDANTE = "/estudante/candidaturas";
    /** A página da vaga, onde a empresa gere as candidaturas. */
    static final String LINK_EMPRESA = "/empresa/vagas/";

    private final CandidaturaRepository repositorio;
    private final NotificacaoService notificacoes;

    public AvisosCandidaturas(PlatformTransactionManager transacoes, CandidaturaRepository repositorio,
                              NotificacaoService notificacoes) {
        super(transacoes);
        this.repositorio = repositorio;
        this.notificacoes = notificacoes;
    }

    @TransactionalEventListener
    public void aoMudar(CandidaturaMudou e) {
        executar(e, () -> repositorio.findById(e.candidaturaId()).ifPresent(c -> {
            List<Aviso> avisos = avisos(c, e);
            if (!avisos.isEmpty()) {
                notificacoes.notificar(avisos, e.autorId());
            }
        }));
    }

    private static List<Aviso> avisos(Candidatura c, CandidaturaMudou e) {
        String vaga = "«" + c.getVaga().getTitulo() + "»";
        String ref = "candidatura:" + c.getId();
        Long estudante = id(c.getEstudante().getUsuario());
        Long empresa = id(c.getVaga().getEmpresa() == null ? null : c.getVaga().getEmpresa().getUsuarioResponsavel());
        String nomeEstudante = c.getEstudante().getUsuario().getNomeCompleto();
        return switch (e.estado()) {
            case SUBMETIDA -> List.of(Aviso.de(empresa, CANDIDATURA_NOVA, "Nova candidatura",
                    nomeEstudante + " candidatou-se a " + vaga + ".", LINK_EMPRESA + c.getVaga().getId(), ref));
            case EM_ENTREVISTA -> List.of(Aviso.de(estudante, ENTREVISTA_MARCADA, "Entrevista marcada",
                    "Entrevista para " + vaga + " em "
                            + dataHora(c.getEntrevista() == null ? null : c.getEntrevista().getDataHora()) + ".",
                    LINK_ESTUDANTE, ref));
            case APROVADA -> List.of(Aviso.de(estudante, OFERTA_RECEBIDA, "Recebeu uma oferta",
                    "A " + c.getVaga().getEmpresa().getNome() + " aprovou-o para " + vaga + ". Responda até "
                            + dataHora(c.getPrazoResposta()) + ".", LINK_ESTUDANTE, ref));
            case NAO_SELECIONADA, REPROVADA -> List.of(Aviso.de(estudante, CANDIDATURA_NAO_SELECIONADA,
                    "Candidatura sem sucesso", "A candidatura a " + vaga + " não avançou.", LINK_ESTUDANTE, ref));
            case EXPIRADA -> {
                String m = "O prazo de resposta da oferta para " + vaga + " terminou.";
                yield List.of(Aviso.de(estudante, OFERTA_EXPIRADA, "Oferta expirada", m, LINK_ESTUDANTE, ref),
                        Aviso.de(empresa, OFERTA_EXPIRADA, "Oferta expirada", m, LINK_EMPRESA + c.getVaga().getId(), ref));
            }
            case CONFIRMADA -> resposta(empresa, nomeEstudante + " confirmou a oferta de " + vaga + ".", ref, c.getVaga().getId());
            case RECUSADA -> resposta(empresa, nomeEstudante + " recusou a oferta de " + vaga + ".", ref, c.getVaga().getId());
            case DESISTIU -> resposta(empresa, nomeEstudante + " desistiu de " + vaga + ".", ref, c.getVaga().getId());
            default -> List.of();
        };
    }

    private static List<Aviso> resposta(Long empresa, String mensagem, String ref, Long vagaId) {
        return List.of(Aviso.de(empresa, OFERTA_RESPONDIDA, "Resposta do candidato", mensagem, LINK_EMPRESA + vagaId, ref));
    }

    private static Long id(Usuario u) {
        return u == null ? null : u.getId();
    }
}
