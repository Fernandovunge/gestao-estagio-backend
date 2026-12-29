package com.insutec.gestao_estagios.instituicao.service;

import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.dto.IdentidadeInstituicao;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.instituicao.repository.InstituicaoRepository;
import com.insutec.gestao_estagios.relatorios.documento.FonteLogotipo;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Optional;

/**
 * O logótipo da instituição (2026-12-29): a coordenação carrega-o em Configuração › Identidade e ele aparece no menu,
 * nas páginas públicas, nos relatórios em PDF e na carta. Sem logótipo mostra-se o selo «IN».
 */
@Service
public class LogotipoService implements FonteLogotipo {

    static final long LIMITE = 1024 * 1024;

    private final InstituicaoRepository instituicoes;
    private final ContaService contaService;
    private final ArmazenamentoFicheiros armazenamento;
    private final UsuarioAtual usuarioAtual;

    public LogotipoService(InstituicaoRepository instituicoes, ContaService contaService,
                           ArmazenamentoFicheiros armazenamento, UsuarioAtual usuarioAtual) {
        this.instituicoes = instituicoes;
        this.contaService = contaService;
        this.armazenamento = armazenamento;
        this.usuarioAtual = usuarioAtual;
    }

    /** A identidade da instituição do sistema, para as páginas públicas e o menu. */
    @Transactional(readOnly = true)
    public IdentidadeInstituicao identidade() {
        return new IdentidadeInstituicao(instituicoes.findFirstByOrderByIdAsc().map(LogotipoService::versao).orElse(null));
    }

    /** O logótipo da instituição do sistema e o seu tipo (image/png ou image/jpeg), se houver. */
    @Transactional(readOnly = true)
    public Optional<Imagem> imagemPublica() {
        return instituicoes.findFirstByOrderByIdAsc().map(Instituicao::getLogotipo)
                .map(f -> new Imagem(armazenamento.bytes(f), f.getTipoConteudo()));
    }

    @Transactional
    public IdentidadeInstituicao guardar(MultipartFile ficheiro, Authentication autor) {
        Instituicao inst = contaService.instituicaoDoAutor(autor);
        Ficheiro novo = armazenamento.guardarImagem(ficheiro, "logotipos", usuarioAtual.usuario(autor), LIMITE,
                "O logótipo tem de ser uma imagem PNG ou JPG.");
        Ficheiro antigo = inst.getLogotipo();
        inst.setLogotipo(novo);
        instituicoes.saveAndFlush(inst);
        if (antigo != null) {
            armazenamento.apagar(antigo);
        }
        return new IdentidadeInstituicao(novo.getId());
    }

    @Transactional
    public IdentidadeInstituicao remover(Authentication autor) {
        Instituicao inst = contaService.instituicaoDoAutor(autor);
        Ficheiro antigo = inst.getLogotipo();
        inst.setLogotipo(null);
        instituicoes.saveAndFlush(inst);
        if (antigo != null) {
            armazenamento.apagar(antigo);
        }
        return new IdentidadeInstituicao(null);
    }

    /** Os bytes do logótipo de uma instituição (para a carta); null se não houver. */
    @Transactional(readOnly = true)
    public byte[] daInstituicao(long instituicaoId) {
        return instituicoes.findById(instituicaoId).map(Instituicao::getLogotipo).map(armazenamento::bytes).orElse(null);
    }

    /** O logótipo da instituição do sistema, para o cabeçalho dos relatórios em PDF; null se não houver. */
    @Override
    @Transactional(readOnly = true)
    public byte[] daInstituicaoPrincipal() {
        return imagemPublica().map(Imagem::bytes).orElse(null);
    }

    private static Long versao(Instituicao i) {
        return i.getLogotipo() == null ? null : i.getLogotipo().getId();
    }

    public record Imagem(byte[] bytes, String tipo) {
    }
}
