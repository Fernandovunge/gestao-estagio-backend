package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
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

import com.insutec.gestao_estagios.seguranca.acessos.SituacaoAcessoContas;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
    private final SituacaoAcessoContas situacao;
    private final EmpresaRepository empresas;

    public GestaoContasService(UsuarioRepository usuarioRepository, UsuarioAtual usuarioAtual,
                               SituacaoAcessoContas situacao, EmpresaRepository empresas) {
        this.usuarioRepository = usuarioRepository;
        this.usuarioAtual = usuarioAtual;
        this.situacao = situacao;
        this.empresas = empresas;
    }

    @Transactional(readOnly = true)
    public Page<ContaResumoResponse> listar(String papel, String termo, Boolean ativa, Pageable pageable) {
        String papelFiltro = papel == null || papel.isBlank() ? null : papel.trim().toUpperCase(Locale.ROOT);
        String termoFiltro = termo == null ? "" : termo.trim();
        Page<Usuario> pagina = usuarioRepository.pesquisar(papelFiltro, termoFiltro, ativa, pageable);
        List<Long> ids = pagina.getContent().stream().map(Usuario::getId).toList();
        Map<Long, Instant> bloqueios = situacao.bloqueadasAte(ids);
        Map<Long, Instant> acessos = situacao.ultimosAcessos(ids);
        return pagina.map(u -> ContaResumoResponse.de(u, bloqueios.get(u.getId()), acessos.get(u.getId())));
    }

    @Transactional(readOnly = true)
    public ContaResumoResponse obter(Long id) {
        Usuario u = obterEntidade(id);
        List<Long> ids = List.of(u.getId());
        return ContaResumoResponse.de(u, situacao.bloqueadasAte(ids).get(u.getId()), situacao.ultimosAcessos(ids).get(u.getId()));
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
            boolean ehAdmin = conta.getPapeis().stream().anyMatch(p -> ADMIN.equals(p.getNome()));
            // Bloqueia os ADMIN ativos: um pedido simultâneo espera e depois vê este estado.
            List<Usuario> adminsAtivos = ehAdmin ? usuarioRepository.adminsAtivosParaAtualizar() : List.of();
            boolean ehAdminAtivo = adminsAtivos.stream().anyMatch(u -> u.getId().equals(conta.getId()));
            if (ehAdminAtivo && adminsAtivos.size() <= 1) {
                throw new RegraNegocioException("Não é possível desativar o último administrador ativo.");
            }
        }

        // A empresa escolhe a senha no registo (2026-12-04): ativar aqui a conta não pode saltar a aprovação.
        if (ativa) {
            empresas.findByUsuarioResponsavel_Id(conta.getId())
                    .filter(e -> e.getEstadoAprovacao() != EstadoAprovacaoEmpresa.APROVADA
                            || !Boolean.TRUE.equals(e.getContaAtiva()))
                    .ifPresent(e -> {
                        throw new RegraNegocioException(
                                "Esta conta é de uma empresa por aprovar ou desativada. Trate da empresa em Empresas.");
                    });
        }

        conta.setContaAtiva(ativa);
        return ContaResumoResponse.de(usuarioRepository.save(conta));
    }

    private Usuario obterEntidade(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Utilizador não encontrado."));
    }
}
