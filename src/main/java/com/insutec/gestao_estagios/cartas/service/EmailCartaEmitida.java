package com.insutec.gestao_estagios.cartas.service;

import com.insutec.gestao_estagios.cartas.entity.PedidoCarta;
import com.insutec.gestao_estagios.cartas.repository.PedidoCartaRepository;
import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Email;
import com.insutec.gestao_estagios.notificacao.service.EmailEspecial;
import com.insutec.gestao_estagios.notificacao.service.ModeloEmail;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** O email da carta emitida: o aviso de sempre, com o PDF guardado em anexo (montado pela fila no momento do envio). */
@Component
public class EmailCartaEmitida implements EmailEspecial {

    private final PedidoCartaRepository repositorio;
    private final EmissaoCartaService emissao;
    private final ModeloEmail modelo;

    public EmailCartaEmitida(PedidoCartaRepository repositorio, EmissaoCartaService emissao, ModeloEmail modelo) {
        this.repositorio = repositorio;
        this.emissao = emissao;
        this.modelo = modelo;
    }

    @Override
    public boolean trata(TipoNotificacao tipo) {
        return tipo == TipoNotificacao.CARTA_EMITIDA;
    }

    @Override
    @Transactional(readOnly = true)
    public Email montar(Notificacao n) {
        long id = Long.parseLong(n.getReferencia().substring("carta:".length()));
        PedidoCarta p = repositorio.findById(id).orElseThrow(() -> new IllegalStateException("Carta " + id + " não encontrada."));
        Email base = modelo.aviso(n);
        return new Email(base.para(), base.assunto(), base.texto(), base.html(),
                List.of(new Email.Anexo(EmissaoCartaService.nomeFicheiro(p), "application/pdf", emissao.bytes(p))));
    }
}
