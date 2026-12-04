package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** Resolve o ano letivo (por omissão o ativo) e o curso de um pedido, sempre dentro da instituição de quem pede. */
@Component
public class AmbitoService {

    private final ContaService contaService;
    private final AnoLetivoRepository anos;
    private final JdbcTemplate jdbc;
    private final UsuarioAtual usuarioAtual;
    private final Clock relogio;

    public AmbitoService(ContaService contaService, AnoLetivoRepository anos, JdbcTemplate jdbc, UsuarioAtual usuarioAtual,
                          Clock relogio) {
        this.contaService = contaService;
        this.anos = anos;
        this.jdbc = jdbc;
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
            List<String> nomes = jdbc.queryForList("select nome from curso where id = ? and instituicao_id = ?", String.class,
                    cursoId, instituicao);
            if (nomes.isEmpty()) {
                throw new RecursoNaoEncontradoException("Curso não encontrado.");
            }
            cursoNome = nomes.get(0);
        }
        LocalDate preparacao = jdbc.query("select inicio from etapa_ano_letivo where ano_letivo_id = ? and tipo = 'PREPARACAO'",
                rs -> rs.next() ? rs.getObject(1, Date.class).toLocalDate() : null, ano.getId());
        return new Ambito(instituicao, ano.getId(), ano.getDesignacao(), ano.getInicio(), ano.getFim(), preparacao, cursoId,
                cursoNome, usuarioAtual.usuario(autor).getNomeCompleto(), relogio.instant());
    }
}
