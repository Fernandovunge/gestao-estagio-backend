package com.insutec.gestao_estagios.instituicao.service;

import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.dto.ContactosInstituicao;
import com.insutec.gestao_estagios.instituicao.dto.IdentidadeInstituicao;
import com.insutec.gestao_estagios.instituicao.dto.NomeInstituicao;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.instituicao.repository.InstituicaoRepository;
import com.insutec.gestao_estagios.relatorios.documento.FonteIdentidade;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.validacao.Telefone;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Os dados da instituição (Configuração › Identidade): o admin muda o nome e a sigla, a coordenação os contactos.
 * Saem nas páginas públicas, no menu e em todos os PDF ({@link FonteIdentidade}).
 */
@Service
public class IdentidadeService implements FonteIdentidade {

    private final InstituicaoRepository instituicoes;
    private final ContaService contaService;
    private final LogotipoService logotipo;

    public IdentidadeService(InstituicaoRepository instituicoes, ContaService contaService, LogotipoService logotipo) {
        this.instituicoes = instituicoes;
        this.contaService = contaService;
        this.logotipo = logotipo;
    }

    /** A instituição do sistema, para todos (sem sessão). */
    @Transactional(readOnly = true)
    public IdentidadeInstituicao publica() {
        return IdentidadeInstituicao.de(principal());
    }

    /** Só o admin: o nome e a sigla saem em todas as cartas e relatórios. A sigla fica em maiúsculas. */
    @Transactional
    public IdentidadeInstituicao mudarNome(NomeInstituicao pedido) {
        Instituicao i = principal();
        i.setNome(pedido.nome().trim().replaceAll("\\s+", " "));
        i.setSigla(pedido.sigla().trim().toUpperCase(Locale.ROOT));
        return IdentidadeInstituicao.de(instituicoes.saveAndFlush(i));
    }

    /** A coordenação: email, telefone (fica +244 XXX XXX XXX) e morada; vazio apaga. */
    @Transactional
    public IdentidadeInstituicao guardarContactos(ContactosInstituicao pedido, Authentication autor) {
        Instituicao i = contaService.instituicaoDoAutor(autor);
        i.setEmailContacto(limpo(pedido.email()));
        i.setTelefone(Telefone.normalizar(pedido.telefone()));
        i.setMorada(limpo(pedido.morada()));
        return IdentidadeInstituicao.de(instituicoes.saveAndFlush(i));
    }

    @Override
    @Transactional(readOnly = true)
    public DadosIdentidade atual() {
        Instituicao i = instituicoes.findFirstByOrderByIdAsc().orElse(null);
        if (i == null) {
            return DadosIdentidade.PADRAO;
        }
        String nome = i.getSigla() == null || i.getSigla().isBlank() ? i.getNome() : i.getNome() + " — " + i.getSigla();
        String contactos = Stream.of(i.getEmailContacto(), i.getTelefone(), i.getMorada())
                .filter(Objects::nonNull).filter(c -> !c.isBlank()).collect(Collectors.joining(" · "));
        return new DadosIdentidade(logotipo.daInstituicaoPrincipal(), nome, contactos);
    }

    private Instituicao principal() {
        return instituicoes.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new RecursoNaoEncontradoException("A instituição ainda não está registada."));
    }

    private static String limpo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim().replaceAll("\\s+", " ");
    }
}
