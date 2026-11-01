
package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.dto.AtualizarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.dto.EmpresaConviteResponse;
import com.insutec.gestao_estagios.empresas.dto.EmpresaResponse;
import com.insutec.gestao_estagios.empresas.dto.RegistrarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.entity.ConviteEmpresa;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.ConviteEmpresaRepository;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.identity.dto.AtivarContaRequest;
import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class EmpresaService {

    private static final Logger log = LoggerFactory.getLogger(EmpresaService.class);

    private static final String PAPEL_EMPRESA = "EMPRESA";

    private static final ZoneId FUSO_ANGOLA = ZoneId.of("Africa/Luanda");

    private static final int VALIDADE_CONVITE_HORAS = 48;

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final Pattern NIF_EMPRESA = Pattern.compile("^\\d{10}$");

    private static final Pattern NIF_BI = Pattern.compile("^\\d{9}[A-Z]{2}\\d{3}$");

    private static final int TAMANHO_SENHA_MINIMO = 8;

    private final EmpresaRepository empresaRepository;
    private final UsuarioRepository usuarioRepository;
    private final PapelRepository papelRepository;
    private final PasswordEncoder passwordEncoder;
    private final ConviteEmpresaRepository conviteEmpresaRepository;

    private final String urlFrontend;

    public EmpresaService(
            EmpresaRepository empresaRepository,
            UsuarioRepository usuarioRepository,
            PapelRepository papelRepository,
            PasswordEncoder passwordEncoder,
            ConviteEmpresaRepository conviteEmpresaRepository,

            @Value("${app.frontend.url}") String urlFrontend)  {

        this.empresaRepository = empresaRepository;
        this.usuarioRepository = usuarioRepository;
        this.papelRepository = papelRepository;
        this.passwordEncoder = passwordEncoder;
        this.conviteEmpresaRepository = conviteEmpresaRepository;

        this.urlFrontend = removerBarraFinal(urlFrontend);
    }

    // =========================================================
    // 1. REGISTO PUBLICO
    // =========================================================

    @Transactional
    public EmpresaResponse registarEmpresa(
            RegistrarEmpresaRequest request,
            Authentication autenticacao) {

        // O registo público não associa contas autenticadas.
        // A conta só será criada após a aprovação administrativa.

        String nif = normalizarNif(request.nif());
        validarFormatoNif(nif);

        String email = normalizarEmail(request.emailContacto());

        // Uma empresa que já estava registada como EXTERNA (de um estágio externo) passa a candidata a parceira.
        Empresa externa = empresaRepository.findByNif(nif)
                .filter(e -> e.getEstadoAprovacao() == EstadoAprovacaoEmpresa.EXTERNA)
                .orElse(null);

        if (empresaRepository.existsByEmailContacto(email)
                && (externa == null || !email.equalsIgnoreCase(externa.getEmailContacto()))) {
            throw new RecursoDuplicadoException(
                    "Já existe uma empresa com este email.");
        }

        if (externa == null && empresaRepository.existsByNif(nif)) {
            throw new RecursoDuplicadoException(
                    "Já existe uma empresa com este NIF."
            );
        }

        Empresa empresa = externa == null ? new Empresa() : externa;

        empresa.setNome(request.nome().trim());
        empresa.setNif(nif);
        empresa.setEmailContacto(email);
        empresa.setTelefone(normalizarOpcional(request.telefone()));
        empresa.setEndereco(normalizarOpcional(request.endereco()));

        empresa.setSetorAtividade(
                normalizarOpcional(request.setorAtividade())
        );

        empresa.setDescricao(
                normalizarOpcional(request.descricao())
        );

        empresa.setEstadoAprovacao(
                EstadoAprovacaoEmpresa.PENDENTE
        );

        // Este campo representa o estado administrativo da empresa.
        // Não concede, por si só, acesso ao sistema.
        empresa.setContaAtiva(false);

        empresa.setUsuarioResponsavel(null);
        empresa.setAprovadaPor(null);
        empresa.setAprovadaEm(null);

        try {
            Empresa guardada =
                    empresaRepository.saveAndFlush(empresa);

            return converterParaResponse(guardada);

        } catch (DataIntegrityViolationException ex) {
            throw new RecursoDuplicadoException(
                    "Já existe uma empresa com estes dados."
            );
        }
    }

    // =========================================================
    // 2. APROVACAO ADMINISTRATIVA
    // =========================================================

    //@Value("${app.frontend.url}")
    //private String urlFrontend;
    @Transactional
    public EmpresaConviteResponse aprovarEmpresa(
            Long id,
            Authentication autenticacao) {

        validarAdministrador(autenticacao);

        Empresa empresa = obterEntidade(id);

        if (empresa.getEstadoAprovacao()
                == EstadoAprovacaoEmpresa.APROVADA) {

            throw new RegraNegocioException(
                    "Esta empresa já foi aprovada. " +
                            "Utilize a operação de reenvio do convite."
            );
        }

        if (empresa.getEstadoAprovacao()
                != EstadoAprovacaoEmpresa.PENDENTE) {

            throw new RegraNegocioException(
                    "Apenas empresas pendentes podem ser aprovadas."
            );
        }

        String email = normalizarEmail(
                empresa.getEmailContacto()
        );

        empresa.setEmailContacto(email);

        Usuario responsavel = empresa.getUsuarioResponsavel();

        if (responsavel == null) {
            responsavel = criarContaEmpresa(empresa);
            empresa.setUsuarioResponsavel(responsavel);
        } else {
            validarContaResponsavel(responsavel, email);
        }

        responsavel.setContaAtiva(false);
        usuarioRepository.save(responsavel);

        Usuario aprovador = obterAdministrador(autenticacao);

        empresa.setAprovadaPor(aprovador);
        empresa.setAprovadaEm(Instant.now());
        empresa.setContaAtiva(true);
        empresa.setEstadoAprovacao(
                EstadoAprovacaoEmpresa.APROVADA
        );

        Empresa guardada = empresaRepository.saveAndFlush(
                empresa
        );

        conviteEmpresaRepository.deleteByEmpresaId(
                guardada.getId()
        );

        return criarConvite(guardada);
    }

// =========================================================
    // 3. CRIACAO DO CONVITE E ENVIO DO EMAIL
    // =========================================================

    private EmpresaConviteResponse criarConvite(
            Empresa empresa) {

        String token = gerarTokenSeguro();

        ZonedDateTime expiracao = ZonedDateTime
                .now(FUSO_ANGOLA)
                .plusHours(VALIDADE_CONVITE_HORAS);

        ConviteEmpresa convite = new ConviteEmpresa(
                token,
                expiracao,
                empresa
        );

        conviteEmpresaRepository.saveAndFlush(convite);

        String link = urlFrontend
                .replaceAll("/+$", "")
                + "/ativar-conta?token="
                + token;

        return new EmpresaConviteResponse(
                empresa.getId(),
                empresa.getNome(),
                empresa.getEmailContacto(),
                link,
                expiracao.toInstant()
        );
    }

    private Usuario criarContaEmpresa(Empresa empresa) {

        String email = normalizarEmail(
                empresa.getEmailContacto()
        );

        if (usuarioRepository.findByEmail(email).isPresent()) {
            throw new RecursoDuplicadoException(
                    "O email de contacto já está associado a outra conta."
            );
        }

        Papel papelEmpresa = papelRepository
                .findByNome(PAPEL_EMPRESA)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "O papel EMPRESA não está configurado."
                ));

        Usuario conta = new Usuario();

        conta.setNomeCompleto(empresa.getNome());
        conta.setEmail(email);

        // Não existe senha temporária enviada por email.
        // A conta está inativa e esta senha aleatória não é comunicada.
        conta.setHashSenha(
                passwordEncoder.encode(
                        UUID.randomUUID() + UUID.randomUUID().toString()
                )
        );

        conta.setContaAtiva(false);
        conta.setContaNaoBloqueada(true);
        // true = a empresa ainda não definiu a senha pelo convite.
        // Distingue esta conta de uma que já foi ativada e depois desativada.
        conta.setAlteracaoSenhaObrigatoria(true);

        conta.setPapeis(
                new HashSet<>(List.of(papelEmpresa))
        );

        return usuarioRepository.save(conta);
    }

    private void validarContaResponsavel(
            Usuario responsavel,
            String emailEmpresa) {

        boolean ehEmpresa = responsavel.getPapeis().stream()
                .anyMatch(papel ->
                        PAPEL_EMPRESA.equals(papel.getNome())
                );

        if (!ehEmpresa) {
            throw new RegraNegocioException(
                    "A conta associada não possui o papel EMPRESA."
            );
        }

        if (!emailEmpresa.equalsIgnoreCase(responsavel.getEmail())) {
            throw new RegraNegocioException(
                    "O email da conta responsável não corresponde " +
                            "ao email de contacto da empresa."
            );
        }
    }


    private void executarDepoisDoCommit(Runnable tarefa) {

        if (!TransactionSynchronizationManager
                .isSynchronizationActive()) {

            throw new IllegalStateException(
                    "Não existe uma transação ativa para agendar o email."
            );
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        tarefa.run();
                    }
                }
        );
    }

    private String gerarTokenSeguro() {

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    // =========================================================
    // 4. ATIVACAO DA CONTA NO PRIMEIRO ACESSO
    // =========================================================

    @Transactional
    public void ativarContaPrimeiroAcesso(
            AtivarContaRequest request) {

        if (request.token() == null || request.token().isBlank()) {
            throw new RegraNegocioException(
                    "O token de ativação é obrigatório."
            );
        }

        validarNovaSenha(request.definirSenha());

        ConviteEmpresa convite = conviteEmpresaRepository
                .findByToken(request.token().trim())
                .orElseThrow(() -> new RegraNegocioException(
                        "Token de ativação inválido ou já utilizado."
                ));

        ZonedDateTime agora = ZonedDateTime.now(FUSO_ANGOLA);

        if (!convite.getDataExpiracao().isAfter(agora)) {
            throw new RegraNegocioException(
                    "O link de ativação expirou. Solicite um novo convite."
            );
        }

        Empresa empresa = convite.getEmpresa();

        if (empresa.getEstadoAprovacao()
                != EstadoAprovacaoEmpresa.APROVADA) {

            throw new RegraNegocioException(
                    "A empresa não está aprovada."
            );
        }

        if (!Boolean.TRUE.equals(empresa.getContaAtiva())) {
            throw new RegraNegocioException(
                    "A conta empresarial encontra-se desativada."
            );
        }

        Usuario responsavel = empresa.getUsuarioResponsavel();

        if (responsavel == null) {
            throw new RegraNegocioException(
                    "A empresa não possui uma conta responsável."
            );
        }

        boolean ehEmpresa = responsavel.getPapeis().stream()
                .anyMatch(papel ->
                        PAPEL_EMPRESA.equals(papel.getNome())
                );

        if (!ehEmpresa) {
            throw new RegraNegocioException(
                    "A conta não possui o papel EMPRESA."
            );
        }

        // Não permitir que um convite antigo altere uma conta ativa.
        if (Boolean.TRUE.equals(responsavel.getContaAtiva())) {
            throw new RegraNegocioException(
                    "Esta conta já foi ativada. Inicie sessão."
            );
        }

        responsavel.setHashSenha(
                passwordEncoder.encode(request.definirSenha())
        );

        responsavel.setContaNaoBloqueada(true);
        responsavel.setContaAtiva(true);
        responsavel.setAlteracaoSenhaObrigatoria(false);

        usuarioRepository.save(responsavel);

        // A eliminação ocorre na mesma transação da ativação.
        // Se houver rollback, a ativação e a eliminação são revertidas.
        conviteEmpresaRepository.delete(convite);
    }

    private void validarNovaSenha(String senha) {

        if (senha == null || senha.isBlank()) {
            throw new RegraNegocioException(
                    "A palavra-passe é obrigatória."
            );
        }

        if (senha.length() < TAMANHO_SENHA_MINIMO) {
            throw new RegraNegocioException(
                    "A palavra-passe deve ter pelo menos " +
                            TAMANHO_SENHA_MINIMO + " caracteres."
            );
        }
    }

    // =========================================================
    // 5. REJEICAO E ESTADO DA EMPRESA
    // =========================================================

    @Transactional
    public EmpresaResponse rejeitarEmpresa(Long id) {

        Empresa empresa = obterEntidade(id);

        if (empresa.getEstadoAprovacao()
                == EstadoAprovacaoEmpresa.APROVADA) {

            throw new RegraNegocioException(
                    "A empresa já foi aprovada. " +
                            "Utilize o procedimento administrativo adequado."
            );
        }

        empresa.setEstadoAprovacao(
                EstadoAprovacaoEmpresa.REJEITADA
        );

        empresa.setAprovadaPor(null);
        empresa.setAprovadaEm(null);

        definirContaResponsavelAtiva(empresa, false);

        conviteEmpresaRepository.deleteByEmpresaId(
                empresa.getId()
        );

        return converterParaResponse(
                empresaRepository.save(empresa)
        );
    }

    @Transactional
    public EmpresaResponse ativarEmpresa(Long id) {

        Empresa empresa = obterEntidade(id);

        if (empresa.getEstadoAprovacao()
                != EstadoAprovacaoEmpresa.APROVADA) {

            throw new RegraNegocioException(
                    "Só é possível ativar uma empresa aprovada."
            );
        }

        empresa.setContaAtiva(true);

        // Reativar também a conta do responsável, mas só se ele já tinha
        // definido a senha. Uma conta que ainda espera o convite continua
        // inativa: a senha dela é aleatória e ninguém a conhece.
        Usuario responsavel = empresa.getUsuarioResponsavel();
        if (responsavel != null
                && !Boolean.TRUE.equals(responsavel.getAlteracaoSenhaObrigatoria())) {
            definirContaResponsavelAtiva(empresa, true);
        }

        return converterParaResponse(
                empresaRepository.save(empresa)
        );
    }

    @Transactional
    public EmpresaResponse desativarEmpresa(Long id) {

        Empresa empresa = obterEntidade(id);

        empresa.setContaAtiva(false);
        definirContaResponsavelAtiva(empresa, false);

        // Impede a utilização de convites ainda pendentes.
        conviteEmpresaRepository.deleteByEmpresaId(
                empresa.getId()
        );

        return converterParaResponse(
                empresaRepository.save(empresa)
        );
    }

    private void definirContaResponsavelAtiva(
            Empresa empresa,
            boolean ativa) {

        Usuario responsavel = empresa.getUsuarioResponsavel();

        if (responsavel == null) {
            return;
        }

        boolean privilegiado = responsavel.getPapeis().stream()
                .anyMatch(papel ->
                        "ADMIN".equals(papel.getNome())
                                || "INSTITUICAO".equals(papel.getNome())
                );

        if (privilegiado) {
            throw new RegraNegocioException(
                    "Não é permitido alterar o estado de uma " +
                            "conta administrativa através deste procedimento."
            );
        }

        responsavel.setContaAtiva(ativa);
        usuarioRepository.save(responsavel);
    }

    // =========================================================
    // 6. ATUALIZACAO DA EMPRESA
    // =========================================================

    @Transactional
    public EmpresaResponse atualizarEmpresa(
            Long id,
            AtualizarEmpresaRequest request) {

        Empresa empresa = obterEntidade(id);

        String emailAntigo = empresa.getEmailContacto();
        String novoEmail = normalizarEmail(
                request.emailContacto()
        );

        boolean emailAlterado =
                !novoEmail.equalsIgnoreCase(emailAntigo);

        if (emailAlterado) {
            sincronizarEmailConta(
                    empresa,
                    emailAntigo,
                    novoEmail
            );
        }

        empresa.setNome(request.nome().trim());
        empresa.setEmailContacto(novoEmail);

        empresa.setTelefone(
                normalizarOpcional(request.telefone())
        );

        empresa.setEndereco(
                normalizarOpcional(request.endereco())
        );

        empresa.setSetorAtividade(
                normalizarOpcional(request.setorAtividade())
        );

        empresa.setDescricao(
                normalizarOpcional(request.descricao())
        );

        Empresa guardada = empresaRepository.save(empresa);

        // Se a conta ainda não foi ativada, o convite antigo foi gerado
        // para o email anterior: deixa de valer. A conta responsável já
        // existe (o email foi sincronizado acima), por isso não se cria
        // outra. O administrador gera o novo link com reenviarConvite.
        if (emailAlterado && aguardaAtivacao(guardada)) {
            conviteEmpresaRepository.deleteByEmpresaId(guardada.getId());
        }

        return converterParaResponse(guardada);
    }

    // =========================================================
    // 7. REENVIO DO CONVITE
    // =========================================================

    /**
     * Gera um novo link de ativação (por exemplo, quando o anterior
     * expirou). Só se aplica a empresas aprovadas cuja conta ainda
     * não foi ativada.
     */
    @Transactional
    public EmpresaConviteResponse reenviarConvite(Long id) {

        Empresa empresa = obterEntidade(id);

        if (empresa.getEstadoAprovacao() != EstadoAprovacaoEmpresa.APROVADA) {
            throw new RegraNegocioException(
                    "Só é possível reenviar o convite a empresas aprovadas."
            );
        }

        if (!Boolean.TRUE.equals(empresa.getContaAtiva())) {
            throw new RegraNegocioException(
                    "A empresa está desativada. Ative-a antes de reenviar o convite."
            );
        }

        if (!aguardaAtivacao(empresa)) {
            throw new RegraNegocioException(
                    "A conta desta empresa já foi ativada."
            );
        }

        conviteEmpresaRepository.deleteByEmpresaId(empresa.getId());

        return criarConvite(empresa);
    }

    private boolean aguardaAtivacao(Empresa empresa) {
        return empresa.getEstadoAprovacao() == EstadoAprovacaoEmpresa.APROVADA
                && empresa.getUsuarioResponsavel() != null
                && !Boolean.TRUE.equals(
                        empresa.getUsuarioResponsavel().getContaAtiva());
    }

    private void sincronizarEmailConta(
            Empresa empresa,
            String emailAntigo,
            String novoEmail) {

        Usuario responsavel = empresa.getUsuarioResponsavel();

        if (responsavel == null
                || !emailAntigo.equalsIgnoreCase(
                responsavel.getEmail()
        )) {
            return;
        }

        usuarioRepository.findByEmail(novoEmail)
                .filter(usuario ->
                        !usuario.getId().equals(responsavel.getId())
                )
                .ifPresent(usuario -> {
                    throw new RecursoDuplicadoException(
                            "Já existe uma conta com este email."
                    );
                });

        responsavel.setEmail(novoEmail);
        usuarioRepository.save(responsavel);
    }

    @Transactional(readOnly = true)
    public Page<EmpresaResponse> listarEmpresas(
            Pageable pageable) {

        // As empresas dos estágios externos não são parceiras.
        return empresaRepository.findByEstadoAprovacaoNot(EstadoAprovacaoEmpresa.EXTERNA, pageable)
                .map(this::converterParaResponse);
    }

    @Transactional(readOnly = true)
    public Page<EmpresaResponse> pesquisarEmpresas(
            String termo,
            Pageable pageable) {

        if (termo == null || termo.isBlank()) {
            return listarEmpresas(pageable);
        }

        String pesquisa = termo.trim();

        return empresaRepository
                .findByNomeContainingIgnoreCaseOrNifContainingIgnoreCase(
                        pesquisa,
                        pesquisa,
                        pageable
                )
                .map(this::converterParaResponse);
    }

    @Transactional(readOnly = true)
    public Page<EmpresaResponse> listarPorEstado(
            EstadoAprovacaoEmpresa estado,
            Pageable pageable) {

        return empresaRepository
                .findByEstadoAprovacao(estado, pageable)
                .map(this::converterParaResponse);
    }

    @Transactional(readOnly = true)
    public EmpresaResponse obterPorId(Long id) {

        return converterParaResponse(obterEntidade(id));
    }

    private Empresa obterEntidade(Long id) {

        return empresaRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Empresa não encontrada."
                ));
    }

    // =========================================================
    // 8. VALIDACOES E UTILITARIOS
    // =========================================================

    private void validarAdministrador(Authentication autenticacao) {

        if (autenticacao == null
                || !autenticacao.isAuthenticated()
                || autenticacao.getAuthorities().stream()
                .noneMatch(autoridade ->
                        "ROLE_ADMIN".equals(autoridade.getAuthority())
                                || "ADMIN".equals(autoridade.getAuthority())
                )) {

            throw new RegraNegocioException(
                    "Apenas um administrador pode aprovar empresas."
            );
        }
    }

    private Usuario obterAdministrador(
            Authentication autenticacao) {

        validarAdministrador(autenticacao);

        Long id;

        try {
            id = Long.parseLong(autenticacao.getName().trim());
        } catch (NumberFormatException ex) {
            throw new RegraNegocioException(
                    "Não foi possível identificar o administrador autenticado."
            );
        }

        Usuario administrador = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "O administrador autenticado não foi encontrado."
                ));

        boolean ehAdministrador = administrador.getPapeis().stream()
                .anyMatch(papel ->
                        "ADMIN".equals(papel.getNome())
                );

        if (!ehAdministrador) {
            throw new RegraNegocioException(
                    "A conta autenticada não possui o papel ADMIN."
            );
        }

        return administrador;
    }

    private String normalizarNif(String nif) {

        if (nif == null || nif.isBlank()) {
            throw new RegraNegocioException(
                    "O NIF é obrigatório."
            );
        }

        return nif.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", "");
    }

    private void validarFormatoNif(String nif) {

        boolean valido =
                NIF_EMPRESA.matcher(nif).matches()
                        || NIF_BI.matcher(nif).matches();

        if (!valido || "999999999".equals(nif)) {
            throw new RegraNegocioException(
                    "NIF inválido. Utilize 10 dígitos para uma " +
                            "empresa ou o formato de BI aplicável ao " +
                            "empresário em nome individual."
            );
        }
    }

    private String normalizarEmail(String email) {

        if (email == null || email.isBlank()) {
            throw new RegraNegocioException(
                    "O email de contacto é obrigatório."
            );
        }

        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizarOpcional(String valor) {

        if (valor == null || valor.isBlank()) {
            return null;
        }

        return valor.trim();
    }

    private String removerBarraFinal(String url) {

        if (url == null || url.isBlank()) {
            throw new IllegalStateException(
                    "A propriedade app.frontend.url é obrigatória."
            );
        }

        return url.trim().replaceAll("/+$", "");
    }

    private String mascararEmail(String email) {

        if (email == null || !email.contains("@")) {
            return "[email inválido]";
        }

        String[] partes = email.split("@", 2);
        String utilizador = partes[0];

        String prefixo = utilizador.length() <= 2
                ? "*"
                : utilizador.substring(0, 2) + "***";

        return prefixo + "@" + partes[1];
    }

    private EmpresaResponse converterParaResponse(
            Empresa empresa) {

        Usuario responsavel = empresa.getUsuarioResponsavel();
        Usuario aprovador = empresa.getAprovadaPor();

        return new EmpresaResponse(
                empresa.getId(),
                empresa.getNome(),
                empresa.getNif(),
                empresa.getEmailContacto(),
                empresa.getTelefone(),
                empresa.getEndereco(),
                empresa.getSetorAtividade(),
                empresa.getDescricao(),
                empresa.getEstadoAprovacao(),
                empresa.getContaAtiva(),
                responsavel != null
                        ? responsavel.getEmail()
                        : null,
                aprovador != null
                        ? aprovador.getNomeCompleto()
                        : null,
                empresa.getAprovadaEm(),
                empresa.getCriadoEm(),
                empresa.getAtualizadoEm()
        );
    }
}
