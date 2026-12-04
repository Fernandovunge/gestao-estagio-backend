package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.repository.AmbitoRepository;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

/** Resolve o ano letivo (por omissão o ativo) e o curso de um pedido, sempre dentro da instituição de quem pede. */
@Component
public class AmbitoService {

    private final ContaService contaService;
    private final AnoLetivoRepository anos;
    private final AmbitoRepository repositorio;
    private final UsuarioAtual usuarioAtual;
    private final Clock relogio;

    public AmbitoService(ContaService contaService, AnoLetivoRepository anos, AmbitoRepository repositorio, UsuarioAtual usuarioAtual,
                          Clock relogio) {
        this.contaService = contaService;
        this.anos = anos;
        this.repositorio = repositorio;
        this.usuarioAtual = usuarioAtual;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public Ambito resolver(Authentication autor, Long anoLetivoId, Long cursoId) {
        long instituicao = contaService.instituicaoDoAutor(autor).getId();
        AnoLetivo ano = anoLetivoId == null
                ? anos.findByInstituicao_IdAndAtivoTrue(instituicao)
                        .orElseThrow(() -> new RegraNegocioException("Não há ano letivo ativo. Escolha um ano letivo."))
                : anos.findByIdAndInstituicao_Id(anoLetivoId, instituicao)
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Ano letivo não encontrado."));
        String cursoNome = null;
        if (cursoId != null) {
            cursoNome = repositorio.nomeCurso(cursoId, instituicao)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Curso não encontrado."));
        }
        LocalDate preparacao = repositorio.inicioPreparacao(ano.getId());
        return new Ambito(instituicao, ano.getId(), ano.getDesignacao(), ano.getInicio(), ano.getFim(), preparacao, cursoId,
                cursoNome, usuarioAtual.usuario(autor).getNomeCompleto(), relogio.instant());
    }
}
