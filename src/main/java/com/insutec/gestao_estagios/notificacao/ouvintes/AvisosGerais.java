package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.eventos.DocumentosAvaliados;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.empresas.eventos.EmpresaRegistada;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import com.insutec.gestao_estagios.externos.eventos.PedidoExternoMudou;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao.*;

/** Avisos dos documentos do estudante, do registo de empresas e do estágio externo. */
@Component
public class AvisosGerais extends OuvinteAvisos {

    static final String LINK_DOCUMENTOS = "/estudante/documentos";

    private final DocumentoEstudanteRepository documentos;
    private final EmpresaRepository empresas;
    private final PedidoEstagioExternoRepository pedidos;
    private final UsuarioRepository usuarios;
    private final NotificacaoService notificacoes;

    public AvisosGerais(PlatformTransactionManager transacoes, DocumentoEstudanteRepository documentos,
                        EmpresaRepository empresas, PedidoEstagioExternoRepository pedidos,
                        UsuarioRepository usuarios, NotificacaoService notificacoes) {
        super(transacoes);
        this.documentos = documentos;
        this.empresas = empresas;
        this.pedidos = pedidos;
        this.usuarios = usuarios;
        this.notificacoes = notificacoes;
    }

    /** Validação em lote: um aviso por estudante. Rejeição: um aviso com o motivo. */
    @TransactionalEventListener
    public void aoAvaliarDocumentos(DocumentosAvaliados ev) {
        executar(ev, () -> {
            List<DocumentoEstudante> lista = documentos.findAllById(ev.documentoIds());
            List<Aviso> avisos = ev.validados() ? validados(lista) : rejeitados(lista);
            enviar(avisos, ev.autorId());
        });
    }

    private static List<Aviso> validados(List<DocumentoEstudante> lista) {
        Map<Long, List<DocumentoEstudante>> porEstudante = new LinkedHashMap<>();
        lista.forEach(d -> porEstudante.computeIfAbsent(d.getEstudante().getUsuario().getId(), k -> new java.util.ArrayList<>())
                .add(d));
        return porEstudante.entrySet().stream().map(par -> Aviso.de(par.getKey(), DOCUMENTO_VALIDADO,
                "Documentos validados", par.getValue().size() + " documento(s) validado(s).", LINK_DOCUMENTOS,
                "documento:" + par.getValue().getFirst().getId())).toList();
    }

    private static List<Aviso> rejeitados(List<DocumentoEstudante> lista) {
        return lista.stream().map(d -> Aviso.de(d.getEstudante().getUsuario().getId(), DOCUMENTO_REJEITADO,
                "Documento rejeitado", "«" + d.getTipoDocumento().getNome() + "» foi rejeitado: "
                        + curto(d.getMotivoRejeicao(), 200), LINK_DOCUMENTOS, "documento:" + d.getId())).toList();
    }

    @TransactionalEventListener
    public void aoRegistarEmpresa(EmpresaRegistada ev) {
        executar(ev, () -> empresas.findById(ev.empresaId()).ifPresent(e -> enviar(
                usuarios.findByPapeis_NomeAndContaAtivaTrue("ADMIN").stream().map(admin -> Aviso.de(admin.getId(),
                        EMPRESA_REGISTADA, "Nova empresa registada", e.getNome() + " pediu registo e aguarda aprovação.",
                        "/inicio", "empresa:" + e.getId())).toList(), null)));
    }

    @TransactionalEventListener
    public void aoMudarPedidoExterno(PedidoExternoMudou ev) {
        executar(ev, () -> pedidos.findById(ev.pedidoId()).ifPresent(p -> enviar(avisos(p), ev.autorId())));
    }

    private List<Aviso> avisos(PedidoEstagioExterno p) {
        Estudante estudante = p.getEstudante();
        String ref = "externo:" + p.getId();
        String empresa = p.getEmpresaNome();
        Long aluno = estudante.getUsuario().getId();
        return switch (p.getEstado()) {
            case PENDENTE -> estudante.getInstituicao() == null ? List.of()
                    : usuarios.findByInstituicao_IdAndPapeis_NomeAndContaAtivaTrue(estudante.getInstituicao().getId(),
                    "INSTITUICAO").stream().map(c -> Aviso.de(c.getId(), EXTERNO_PEDIDO, "Pedido de estágio externo",
                    estudante.getUsuario().getNomeCompleto() + " pediu aprovação de um estágio na " + empresa + ".",
                    "/coordenacao/estagios-externos", ref)).toList();
            case APROVADO -> aprovado(p, aluno, empresa, ref);
            case REJEITADO -> List.of(Aviso.de(aluno, EXTERNO_RESPONDIDO, "Estágio externo rejeitado",
                    "O seu pedido de estágio na " + empresa + " foi rejeitado: " + curto(p.getMotivoRejeicao(), 200),
                    "/estudante/estagio-externo", ref));
            default -> List.of();
        };
    }

    /** Num estágio já concluído, o orientador fica também a saber que tem o relatório para avaliar. */
    private static List<Aviso> aprovado(PedidoEstagioExterno p, Long aluno, String empresa, String ref) {
        Aviso estudante = Aviso.de(aluno, EXTERNO_RESPONDIDO, "Estágio externo aprovado",
                "O seu pedido de estágio na " + empresa + " foi aprovado.", "/estudante/estagio-externo", ref);
        var e = p.getEstagio();
        if (!p.isConcluido() || e == null || e.getOrientador() == null || e.getOrientador().getUsuario() == null) {
            return List.of(estudante);
        }
        return List.of(estudante, Aviso.de(e.getOrientador().getUsuario().getId(), EXTERNO_PARA_AVALIAR,
                "Relatório para avaliar", "Tem um relatório de estágio externo para avaliar: "
                        + p.getEstudante().getUsuario().getNomeCompleto() + " (" + empresa + ").",
                "/orientador/estagios/" + e.getId(), ref));
    }

    private void enviar(List<Aviso> avisos, Long autorId) {
        if (!avisos.isEmpty()) {
            notificacoes.notificar(avisos, autorId);
        }
    }
}
