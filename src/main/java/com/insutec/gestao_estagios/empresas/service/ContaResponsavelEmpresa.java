package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** A conta de utilizador da pessoa responsável pela empresa (papel EMPRESA). */
@Component
public class ContaResponsavelEmpresa {

    static final String PAPEL_EMPRESA = "EMPRESA";

    private final UsuarioRepository usuarios;
    private final PapelRepository papeis;
    private final PasswordEncoder passwordEncoder;

    public ContaResponsavelEmpresa(UsuarioRepository usuarios, PapelRepository papeis, PasswordEncoder passwordEncoder) {
        this.usuarios = usuarios;
        this.papeis = papeis;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Cria a conta, inativa até a aprovação. Com senha: a escolhida no registo. Sem senha (registos antigos): uma
     * aleatória que ninguém conhece, até a empresa a definir pelo convite.
     */
    public Usuario criar(Empresa empresa, String senha) {
        String email = normalizarEmail(empresa.getEmailContacto());
        if (usuarios.findByEmail(email).isPresent()) {
            throw new RecursoDuplicadoException("O email de contacto já está associado a outra conta.");
        }
        Papel papelEmpresa = papeis.findByNome(PAPEL_EMPRESA)
                .orElseThrow(() -> new RecursoNaoEncontradoException("O papel EMPRESA não está configurado."));

        Usuario conta = new Usuario();
        conta.setNomeCompleto(empresa.getNome());
        conta.setEmail(email);
        conta.setHashSenha(passwordEncoder.encode(
                senha != null ? senha : UUID.randomUUID() + UUID.randomUUID().toString()));
        conta.setContaAtiva(false);
        conta.setContaNaoBloqueada(true);
        // true = a empresa ainda não definiu a senha (só nos registos antigos, pelo convite).
        // Distingue esta conta de uma que já foi ativada e depois desativada.
        conta.setAlteracaoSenhaObrigatoria(senha == null);
        conta.setPapeis(new HashSet<>(List.of(papelEmpresa)));
        return usuarios.save(conta);
    }

    /** A conta já associada tem de ser de empresa e ter o mesmo email que a empresa. */
    public void validar(Usuario responsavel, String emailEmpresa) {
        if (!ehEmpresa(responsavel)) {
            throw new RegraNegocioException("A conta associada não possui o papel EMPRESA.");
        }
        if (!emailEmpresa.equalsIgnoreCase(responsavel.getEmail())) {
            throw new RegraNegocioException(
                    "O email da conta responsável não corresponde ao email de contacto da empresa.");
        }
    }

    /** Liga ou desliga a conta do responsável; nunca a de um administrador. */
    public void definirAtiva(Empresa empresa, boolean ativa) {
        Usuario responsavel = empresa.getUsuarioResponsavel();
        if (responsavel == null) {
            return;
        }
        boolean privilegiado = responsavel.getPapeis().stream()
                .anyMatch(p -> "ADMIN".equals(p.getNome()) || "INSTITUICAO".equals(p.getNome()));
        if (privilegiado) {
            throw new RegraNegocioException(
                    "Não é permitido alterar o estado de uma conta administrativa através deste procedimento.");
        }
        responsavel.setContaAtiva(ativa);
        usuarios.save(responsavel);
    }

    /** Quando o email da empresa muda e era também o de entrada da conta, a conta passa a usar o novo. */
    public void sincronizarEmail(Empresa empresa, String emailAntigo, String novoEmail) {
        Usuario responsavel = empresa.getUsuarioResponsavel();
        if (responsavel == null || !emailAntigo.equalsIgnoreCase(responsavel.getEmail())) {
            return;
        }
        usuarios.findByEmail(novoEmail)
                .filter(u -> !u.getId().equals(responsavel.getId()))
                .ifPresent(u -> {
                    throw new RecursoDuplicadoException("Já existe uma conta com este email.");
                });
        responsavel.setEmail(novoEmail);
        usuarios.save(responsavel);
    }

    static boolean ehEmpresa(Usuario conta) {
        return conta.getPapeis().stream().anyMatch(p -> PAPEL_EMPRESA.equals(p.getNome()));
    }

    /** Aprovada, mas a pessoa responsável ainda não ativou a conta. */
    static boolean aguardaAtivacao(Empresa empresa) {
        return empresa.getEstadoAprovacao() == EstadoAprovacaoEmpresa.APROVADA
                && empresa.getUsuarioResponsavel() != null
                && !Boolean.TRUE.equals(empresa.getUsuarioResponsavel().getContaAtiva());
    }

    /**
     * O email de contacto é também o de entrada de uma conta que já foi (ou pode ter sido) usada: então só muda pelo
     * pedido com link. Muda-se diretamente só enquanto a conta nunca foi ativada: empresa por aprovar, rejeitada, ou
     * aprovada à espera da ativação (empresa ativa, responsável ainda inativo). Uma empresa desativada fica bloqueada.
     */
    static boolean emailDeEntradaEmUso(Empresa empresa, String emailAntigo) {
        Usuario responsavel = empresa.getUsuarioResponsavel();
        if (responsavel == null || emailAntigo == null || !emailAntigo.equalsIgnoreCase(responsavel.getEmail())) {
            return false;
        }
        EstadoAprovacaoEmpresa estado = empresa.getEstadoAprovacao();
        boolean nuncaAtivada = estado == EstadoAprovacaoEmpresa.PENDENTE || estado == EstadoAprovacaoEmpresa.REJEITADA
                || (estado == EstadoAprovacaoEmpresa.APROVADA && Boolean.TRUE.equals(empresa.getContaAtiva())
                && !Boolean.TRUE.equals(responsavel.getContaAtiva()));
        return !nuncaAtivada;
    }

    static String normalizarEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new RegraNegocioException("O email de contacto é obrigatório.");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
