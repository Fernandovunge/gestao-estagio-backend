package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.eventos.EstagioRegistado;
import com.insutec.gestao_estagios.estagios.eventos.RegistoAvaliado;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.PedidoInterrupcaoRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.CanalTempoReal;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao.*;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.supervisores.entity.Supervisor;

/** Avisos do estágio e dos registos diários (spec da Fase 6, Parte 2). */
@Component
public class AvisosEstagio extends OuvinteAvisos {

    static final String LINK_ESTUDANTE = "/estudante/estagio";
    static final String LINK_COORDENACAO = "/coordenacao";

    private final EstagioRepository estagios;
    private final RegistoDiarioRepository registos;
    private final PedidoInterrupcaoRepository pedidos;
    private final UsuarioRepository usuarios;
    private final NotificacaoService notificacoes;
    private final CanalTempoReal canal;

    public AvisosEstagio(PlatformTransactionManager transacoes, EstagioRepository estagios,
                         RegistoDiarioRepository registos, PedidoInterrupcaoRepository pedidos,
                         UsuarioRepository usuarios, NotificacaoService notificacoes, CanalTempoReal canal) {
        super(transacoes);
        this.estagios = estagios;
        this.registos = registos;
        this.pedidos = pedidos;
        this.usuarios = usuarios;
        this.notificacoes = notificacoes;
        this.canal = canal;
    }

    @TransactionalEventListener
    public void aoRegistar(EstagioRegistado ev) {
        executar(ev, () -> estagios.findById(ev.estagioId()).ifPresent(e -> {
            // A página «O meu estágio» aberta volta a pedir o estágio (o que falta, as pessoas, o estado).
            canal.sinal(estudante(e), "estagio", Map.of("id", e.getId()));
            enviar(avisos(e, ev), ev.autorId());
        }));
    }

    @TransactionalEventListener
    public void aoAvaliarRegisto(RegistoAvaliado ev) {
        executar(ev, () -> registos.findById(ev.registoId()).ifPresent(r -> {
            String dia = data(r.getData());
            Aviso aviso = ev.falta()
                    ? Aviso.de(estudante(r.getEstagio()), FALTA_MARCADA, "Falta marcada",
                    "Foi marcada falta no dia " + dia + ".", LINK_ESTUDANTE, "registo:" + r.getId())
                    : Aviso.de(estudante(r.getEstagio()), REGISTO_DEVOLVIDO, "Registo devolvido",
                    "O registo de " + dia + " foi devolvido: " + curto(r.getComentarioDevolucao(), 200),
                    LINK_ESTUDANTE, "registo:" + r.getId());
            enviar(List.of(aviso), ev.autorId());
        }));
    }

    private void enviar(List<Aviso> avisos, Long autorId) {
        if (!avisos.isEmpty()) {
            notificacoes.notificar(avisos, autorId);
        }
    }

    private List<Aviso> avisos(Estagio e, EstagioRegistado ev) {
        String ref = "estagio:" + e.getId();
        String nome = e.getEstudante().getUsuario().getNomeCompleto();
        String empresa = e.getEmpresa().getNome();
        Long estudante = estudante(e);
        Long supervisor = e.getSupervisor() == null ? null : id(e.getSupervisor().getUsuario());
        Long orientador = e.getOrientador() == null ? null : id(e.getOrientador().getUsuario());
        String linkSupervisor = "/supervisor/estagios/" + e.getId();
        String linkOrientador = "/orientador/estagios/" + e.getId();
        return switch (ev.evento()) {
            case INICIADO -> {
                String m = "O estágio de " + nome + " na " + empresa + " começou hoje.";
                List<Aviso> a = new ArrayList<>();
                a.add(Aviso.de(estudante, ESTAGIO_INICIADO, "Estágio iniciado", m, LINK_ESTUDANTE, ref));
                a.add(Aviso.de(supervisor, ESTAGIO_INICIADO, "Estágio iniciado", m, linkSupervisor, ref));
                a.add(Aviso.de(orientador, ESTAGIO_INICIADO, "Estágio iniciado", m, linkOrientador, ref));
                yield semNulos(a);
            }
            // Os estágios numa empresa nascem da candidatura (há avisos próprios); o interno nasce da coordenação.
            case CRIADO -> !e.isInterno() ? List.of() : semNulos(List.of(
                    Aviso.de(estudante, ESTAGIO_INTERNO, "Estágio interno marcado", "O seu estágio no " + empresa + " · "
                            + e.getSetor() + " começa a " + data(e.getDataInicio()) + ".", LINK_ESTUDANTE, ref),
                    Aviso.de(orientador, ORIENTADOR_ATRIBUIDO, "Novo estágio para orientar",
                            "Foi atribuído como orientador do estágio interno de " + nome + " (" + e.getSetor() + ").",
                            linkOrientador, ref)));
            case ORIENTADOR_ATRIBUIDO -> semNulos(List.of(Aviso.de(orientador, ORIENTADOR_ATRIBUIDO,
                    "Novo estágio para orientar",
                    "Foi atribuído como orientador do estágio de " + nome + " na " + empresa + ".",
                    linkOrientador, ref),
                    Aviso.de(estudante, ORIENTADOR_ATRIBUIDO, "Orientador atribuído",
                            "O seu orientador é " + nomeDe(e.getOrientador()) + ".", LINK_ESTUDANTE, ref)));
            case SUPERVISOR_TROCADO -> semNulos(List.of(Aviso.de(supervisor, SUPERVISOR_ATRIBUIDO,
                    "Novo estágio para supervisionar", "Passou a supervisionar o estágio de " + nome + ".",
                    linkSupervisor, ref),
                    Aviso.de(estudante, SUPERVISOR_ATRIBUIDO, "Supervisor alterado",
                            "O seu supervisor passou a ser " + nomeDe(e.getSupervisor()) + ".", LINK_ESTUDANTE, ref)));
            // A empresa preparou (pode repetir-se): o estudante fica a saber quem o supervisiona. No externo quem
            // regista é o orientador (confirmação do horário) e não há supervisor com conta.
            case PREPARADO -> e.isExterno() || e.getSupervisor() == null ? List.of() : List.of(Aviso.de(estudante,
                    SUPERVISOR_ATRIBUIDO, "Supervisor indicado", "O seu supervisor na " + empresa + " é "
                            + nomeDe(e.getSupervisor()) + ". O estágio começa a " + data(e.getDataInicio()) + ".",
                    LINK_ESTUDANTE, ref));
            case HORARIO_ALTERADO -> List.of(Aviso.de(estudante, ESTAGIO_ALTERADO, "Estágio alterado",
                    "O horário do seu estágio foi alterado.", LINK_ESTUDANTE, ref));
            case DATA_FIM_ALTERADA -> List.of(Aviso.de(estudante, ESTAGIO_ALTERADO, "Estágio alterado",
                    "A data de fim do seu estágio passou para " + data(e.getDataFim()) + ".", LINK_ESTUDANTE, ref));
            case PEDIDO_INTERRUPCAO -> coordenacao(e).stream().map(u -> Aviso.de(u.getId(), INTERRUPCAO_PEDIDA,
                    "Pedido de interrupção", "Pedido de interrupção do estágio de " + nome + ".",
                    LINK_COORDENACAO, ref)).toList();
            case PEDIDO_RECUSADO -> semNulos(List.of(Aviso.de(quemPediu(e, EstadoPedido.RECUSADO), INTERRUPCAO_RESPONDIDA,
                    "Pedido de interrupção recusado",
                    "O pedido de interrupção do estágio de " + nome + " foi recusado.", null, ref)));
            case INTERROMPIDO -> {
                List<Aviso> a = new ArrayList<>();
                a.add(Aviso.de(estudante, ESTAGIO_INTERROMPIDO, "Estágio interrompido",
                        "O seu estágio na " + empresa + " foi interrompido.", LINK_ESTUDANTE, ref));
                // Só há pedido ACEITE quando a interrupção veio dele (depois de interrompido nada mais se aceita).
                Long pediu = quemPediu(e, EstadoPedido.ACEITE);
                if (pediu != null && !Objects.equals(pediu, estudante)) {
                    a.add(Aviso.de(pediu, INTERRUPCAO_RESPONDIDA, "Pedido de interrupção aceite",
                            "O pedido de interrupção do estágio de " + nome + " foi aceite.", null, ref));
                }
                yield a;
            }
            case CONCLUIDO -> {
                String m = "O estágio de " + nome + " na " + empresa + " terminou.";
                List<Aviso> a = new ArrayList<>();
                a.add(Aviso.de(estudante, ESTAGIO_CONCLUIDO, "Estágio concluído", m, LINK_ESTUDANTE, ref));
                if (orientador != null) {
                    a.add(Aviso.de(orientador, ESTAGIO_CONCLUIDO, "Estágio concluído", m, linkOrientador, ref)
                            .semEmail());
                }
                yield a;
            }
            default -> List.of();
        };
    }

    /** Quem fez o pedido de interrupção mais recente deste estágio com o estado dado (ou null). */
    private Long quemPediu(Estagio e, EstadoPedido estado) {
        return pedidos.findByEstagio_IdOrderByCriadoEmDesc(e.getId()).stream()
                .filter(p -> p.getEstado() == estado)
                .findFirst()
                .map(p -> id(p.getPedidoPor()))
                .orElse(null);
    }

    private List<Usuario> coordenacao(Estagio e) {
        if (e.getEstudante().getInstituicao() == null) {
            return List.of();
        }
        return usuarios.findByInstituicao_IdAndPapeis_NomeAndContaAtivaTrue(e.getEstudante().getInstituicao().getId(),
                "INSTITUICAO");
    }

    private static String nomeDe(Supervisor s) {
        return s == null ? "—" : s.getUsuario().getNomeCompleto();
    }

    private static String nomeDe(Orientador o) {
        return o == null ? "—" : o.getUsuario().getNomeCompleto();
    }

    private static Long estudante(Estagio e) {
        return id(e.getEstudante().getUsuario());
    }

    private static List<Aviso> semNulos(List<Aviso> avisos) {
        return avisos.stream().filter(a -> a.destinatarioId() != null).toList();
    }

    private static Long id(Usuario u) {
        return u == null ? null : u.getId();
    }
}
