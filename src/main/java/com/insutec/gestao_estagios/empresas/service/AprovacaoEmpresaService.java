package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.dto.EmpresaConviteResponse;
import com.insutec.gestao_estagios.empresas.dto.EmpresaResponse;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static com.insutec.gestao_estagios.empresas.service.ContaResponsavelEmpresa.aguardaAtivacao;
import static com.insutec.gestao_estagios.empresas.service.ContaResponsavelEmpresa.normalizarEmail;

/** O que o administrador decide sobre uma empresa: aprovar, rejeitar, ativar, desativar e reenviar o convite. */
@Service
public class AprovacaoEmpresaService {

    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final ContaResponsavelEmpresa contas;
    private final ConvitesEmpresa convites;
    private final RespostasEmpresa respostas;

    public AprovacaoEmpresaService(EmpresaRepository empresas, UsuarioRepository usuarios,
                                   ContaResponsavelEmpresa contas, ConvitesEmpresa convites,
                                   RespostasEmpresa respostas) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.contas = contas;
        this.convites = convites;
        this.respostas = respostas;
    }

    @Transactional
    public EmpresaConviteResponse aprovarEmpresa(Long id, Authentication autenticacao) {
        validarAdministrador(autenticacao);
        Empresa empresa = obter(id);

        if (empresa.getEstadoAprovacao() == EstadoAprovacaoEmpresa.APROVADA) {
            throw new RegraNegocioException(
                    "Esta empresa já foi aprovada. Utilize a operação de reenvio do convite.");
        }
        if (empresa.getEstadoAprovacao() != EstadoAprovacaoEmpresa.PENDENTE) {
            throw new RegraNegocioException("Apenas empresas pendentes podem ser aprovadas.");
        }

        String email = normalizarEmail(empresa.getEmailContacto());
        empresa.setEmailContacto(email);

        Usuario responsavel = empresa.getUsuarioResponsavel();
        if (responsavel == null) {
            responsavel = contas.criar(empresa, null);
            empresa.setUsuarioResponsavel(responsavel);
        } else {
            contas.validar(responsavel, email);
        }

        // Senha escolhida no registo: a conta fica ativa já. Sem senha (registo antigo): espera o link do convite.
        boolean senhaDefinida = !Boolean.TRUE.equals(responsavel.getAlteracaoSenhaObrigatoria());
        responsavel.setContaAtiva(senhaDefinida);
        usuarios.save(responsavel);

        empresa.setAprovadaPor(obterAdministrador(autenticacao));
        empresa.setAprovadaEm(Instant.now());
        empresa.setContaAtiva(true);
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA);
        Empresa guardada = empresas.saveAndFlush(empresa);
        convites.apagar(guardada);

        if (senhaDefinida) {
            return EmpresaConviteResponse.ativada(guardada.getId(), guardada.getNome(), guardada.getEmailContacto());
        }
        return convites.criar(guardada);
    }

    @Transactional
    public EmpresaResponse rejeitarEmpresa(Long id) {
        Empresa empresa = obter(id);
        if (empresa.getEstadoAprovacao() == EstadoAprovacaoEmpresa.APROVADA) {
            throw new RegraNegocioException(
                    "A empresa já foi aprovada. Utilize o procedimento administrativo adequado.");
        }
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.REJEITADA);
        empresa.setAprovadaPor(null);
        empresa.setAprovadaEm(null);
        contas.definirAtiva(empresa, false);
        convites.apagar(empresa);
        return respostas.de(empresas.save(empresa));
    }

    @Transactional
    public EmpresaResponse ativarEmpresa(Long id) {
        Empresa empresa = obter(id);
        if (empresa.getEstadoAprovacao() != EstadoAprovacaoEmpresa.APROVADA) {
            throw new RegraNegocioException("Só é possível ativar uma empresa aprovada.");
        }
        empresa.setContaAtiva(true);

        // Reativar também a conta do responsável, mas só se ele já tinha definido a senha. Uma conta que ainda
        // espera o convite continua inativa: a senha dela é aleatória e ninguém a conhece.
        Usuario responsavel = empresa.getUsuarioResponsavel();
        if (responsavel != null && !Boolean.TRUE.equals(responsavel.getAlteracaoSenhaObrigatoria())) {
            contas.definirAtiva(empresa, true);
        }
        return respostas.de(empresas.save(empresa));
    }

    @Transactional
    public EmpresaResponse desativarEmpresa(Long id) {
        Empresa empresa = obter(id);
        empresa.setContaAtiva(false);
        contas.definirAtiva(empresa, false);
        // Impede a utilização de convites ainda pendentes.
        convites.apagar(empresa);
        return respostas.de(empresas.save(empresa));
    }

    /**
     * Gera um novo link de ativação (por exemplo, quando o anterior expirou). Só se aplica a empresas aprovadas cuja
     * conta ainda não foi ativada.
     */
    @Transactional
    public EmpresaConviteResponse reenviarConvite(Long id) {
        Empresa empresa = obter(id);
        if (empresa.getEstadoAprovacao() != EstadoAprovacaoEmpresa.APROVADA) {
            throw new RegraNegocioException("Só é possível reenviar o convite a empresas aprovadas.");
        }
        if (!Boolean.TRUE.equals(empresa.getContaAtiva())) {
            throw new RegraNegocioException("A empresa está desativada. Ative-a antes de reenviar o convite.");
        }
        if (!aguardaAtivacao(empresa)) {
            throw new RegraNegocioException("A conta desta empresa já foi ativada.");
        }
        convites.apagar(empresa);
        return convites.criar(empresa);
    }

    private Empresa obter(Long id) {
        return empresas.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empresa não encontrada."));
    }

    private static void validarAdministrador(Authentication autenticacao) {
        if (autenticacao == null
                || !autenticacao.isAuthenticated()
                || autenticacao.getAuthorities().stream().noneMatch(a ->
                        "ROLE_ADMIN".equals(a.getAuthority()) || "ADMIN".equals(a.getAuthority()))) {
            throw new RegraNegocioException("Apenas um administrador pode aprovar empresas.");
        }
    }

    private Usuario obterAdministrador(Authentication autenticacao) {
        validarAdministrador(autenticacao);
        long id;
        try {
            id = Long.parseLong(autenticacao.getName().trim());
        } catch (NumberFormatException ex) {
            throw new RegraNegocioException("Não foi possível identificar o administrador autenticado.");
        }
        Usuario administrador = usuarios.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "O administrador autenticado não foi encontrado."));
        if (administrador.getPapeis().stream().noneMatch(p -> "ADMIN".equals(p.getNome()))) {
            throw new RegraNegocioException("A conta autenticada não possui o papel ADMIN.");
        }
        return administrador;
    }
}
