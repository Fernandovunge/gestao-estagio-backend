package com.insutec.gestao_estagios.cartas.service;

import com.insutec.gestao_estagios.cartas.entity.PedidoCarta;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.springframework.stereotype.Component;

import java.util.List;

/** Os avisos (sino e, conforme o tipo, email) de cada passo de um pedido de carta. Referência "carta:<id>". */
@Component
public class AvisosCarta {

    private final NotificacaoService notificacoes;
    private final UsuarioRepository usuarios;

    public AvisosCarta(NotificacaoService notificacoes, UsuarioRepository usuarios) {
        this.notificacoes = notificacoes;
        this.usuarios = usuarios;
    }

    private static String ref(PedidoCarta p) {
        return "carta:" + p.getId();
    }

    private static String nome(PedidoCarta p) {
        return p.getEstudante().getUsuario().getNomeCompleto();
    }

    /** À Coordenação de Estágios: pedido novo ou devolvido pelo coordenador do curso. */
    void aCoordenacao(PedidoCarta p, TipoNotificacao tipo, String titulo, String mensagem, Long autorId) {
        List<Aviso> avisos = usuarios.findByInstituicao_IdAndPapeis_NomeAndContaAtivaTrue(p.getEstudante().getInstituicao().getId(), "INSTITUICAO")
                .stream().map(u -> Aviso.de(u.getId(), tipo, titulo, mensagem, "/coordenacao/cartas", ref(p))).toList();
        notificacoes.notificar(avisos, autorId);
    }

    void pedida(PedidoCarta p, Long autorId) {
        aCoordenacao(p, TipoNotificacao.CARTA_PEDIDA, "Pedido de carta de estágio",
                nome(p) + " pediu uma carta de estágio para a " + p.getEntidade() + ".", autorId);
    }

    void devolvida(PedidoCarta p, Long autorId) {
        aCoordenacao(p, TipoNotificacao.CARTA_DEVOLVIDA, "Carta de estágio devolvida",
                "A carta de " + nome(p) + " para a " + p.getEntidade() + " foi devolvida: " + p.getMotivo(), autorId);
    }

    void paraAssinar(PedidoCarta p, long coordenadorId, Long autorId) {
        notificacoes.notificar(List.of(
                Aviso.de(coordenadorId, TipoNotificacao.CARTA_PARA_ASSINAR, "Carta de estágio para assinar",
                        "A carta de " + nome(p) + " para a " + p.getEntidade() + " está pronta para assinar.", "/coordenador-curso/cartas", ref(p)),
                Aviso.de(p.getEstudante().getId(), TipoNotificacao.CARTA_EM_ASSINATURA, "Carta de estágio em assinatura",
                        "A carta para a " + p.getEntidade() + " foi enviada ao coordenador do curso para assinatura.", "/estudante/cartas", ref(p))),
                autorId);
    }

    void aoEstudante(PedidoCarta p, TipoNotificacao tipo, String titulo, String mensagem, Long autorId) {
        notificacoes.notificar(List.of(Aviso.de(p.getEstudante().getId(), tipo, titulo, mensagem, "/estudante/cartas", ref(p))), autorId);
    }
}
