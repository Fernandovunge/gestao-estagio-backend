package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.identity.dto.ContaResumoResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Vista central de todas as contas para o administrador.
 * A criação continua nas rotas de cada tipo (estudantes, orientadores…),
 * porque cada uma precisa de dados diferentes.
 */
@Service
public class GestaoContasService {

    private static final String ADMIN = "ADMIN";

    private final UsuarioRepository usuarioRepository;
    private final UsuarioAtual usuarioAtual;

    public GestaoContasService(UsuarioRepository usuarioRepository, UsuarioAtual usuarioAtual) {
        this.usuarioRepository = usuarioRepository;
        this.usuarioAtual = usuarioAtual;
    }

    @Transactional(readOnly = true)
    public Page<ContaResumoResponse> listar(String papel, String termo, Boolean ativa, Pageable pageable) {
        String papelFiltro = papel == null || papel.isBlank() ? null : papel.trim().toUpperCase(Locale.ROOT);
        String termoFiltro = termo == null ? "" : termo.trim();
        return usuarioRepository.pesquisar(papelFiltro, termoFiltro, ativa, pageable)
                .map(ContaResumoResponse::de);
    }

    @Transactional(readOnly = true)
    public ContaResumoResponse obter(Long id) {
        return ContaResumoResponse.de(obterEntidade(id));
    }

    /**
     * O admin não se desativa a si próprio, e o último admin ativo não
     * pode ser desativado (o sistema ficaria sem administração).
     * A conta desativada fica bloqueada logo no pedido seguinte.
     */
    @Transactional
    public ContaResumoResponse definirAtiva(Long id, boolean ativa, Authentication autor) {
        Usuario conta = obterEntidade(id);

        if (!ativa) {
            if (conta.getId().equals(usuarioAtual.id(autor))) {
                throw new RegraNegocioException("Não pode desativar a sua própria conta.");
            }
            boolean ehAdminAtivo = Boolean.TRUE.equals(conta.getContaAtiva())
                    && conta.getPapeis().stream().anyMatch(p -> ADMIN.equals(p.getNome()));
            if (ehAdminAtivo && usuarioRepository.countByPapeis_NomeAndContaAtivaTrue(ADMIN) <= 1) {
                throw new RegraNegocioException("Não é possível desativar o último administrador ativo.");
            }
        }

        conta.setContaAtiva(ativa);
        return ContaResumoResponse.de(usuarioRepository.save(conta));
    }

    private Usuario obterEntidade(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Utilizador não encontrado."));
    }
}
