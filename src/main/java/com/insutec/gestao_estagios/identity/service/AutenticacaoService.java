package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.config.JwtProperties;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.dto.LoginRequest;
import com.insutec.gestao_estagios.identity.dto.LoginResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.CredenciasIncorretas;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AutenticacaoService {

    private final UsuarioRepository usuarioRepository;
    private final EstudanteRepository estudanteRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties propriedades;

    public AutenticacaoService(
            UsuarioRepository usuarioRepository,
            EstudanteRepository estudanteRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties propriedades
    ){
        this.usuarioRepository = usuarioRepository;
        this.estudanteRepository = estudanteRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.propriedades = propriedades;
    }

    /**
     *
     * @param request
     * @return  LoginResponse(
     *                         token,
     *                         "Bearer",
     *                         propriedades.getExpiracao(),
     *                         Boolean.TRUE.equals(usuario.getAlteracaoSenhaObrigatoria()),
     *                         papeis
     *                 )
     */
    @Transactional(readOnly = true)
    public LoginResponse autenticar(LoginRequest request){
        // O identificador pode ser o número de estudante ou o email.
        String identificador = request.identificador().trim();

        Usuario usuario;
        Optional<Estudante> resultado =
                estudanteRepository.findByNumeroEstudanteIgnoreCase(identificador);

        if(resultado.isPresent()){
            usuario = resultado.get().getUsuario();
        }else {
            usuario = usuarioRepository
                    .findByEmail(identificador.toLowerCase(Locale.ROOT))
                    .orElseThrow(this::credenciaisInvalidas);
        }

        if(!Boolean.TRUE.equals(usuario.getContaAtiva()) || !Boolean.TRUE.equals(usuario.getContaNaoBloqueada())){
            throw new CredenciasIncorretas(HttpStatus.UNAUTHORIZED,"Credencias inválidas ou conta indisponivel");
        }
        if(!passwordEncoder.matches(request.senha(),usuario.getHashSenha())){
            throw new CredenciasIncorretas(HttpStatus.UNAUTHORIZED,"Credencias inválidas ou conta indisponivel");
        }

        Set<String> papeis = usuario.getPapeis()
                .stream()
                .map( papel -> papel.getNome())
                .collect(Collectors.toSet());;

                String token = jwtService.gerarToken(usuario);

                return new LoginResponse(
                        token,
                        "Bearer",
                        propriedades.getExpiracao(),
                        Boolean.TRUE.equals(usuario.getAlteracaoSenhaObrigatoria()),
                        papeis
                );
    }

    @Transactional
    public LoginResponse alterarSenha(Long id, String senhaAtual, String novaSenha){
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("A conta de utilizador não foi encontrada"));

        if(!Boolean.TRUE.equals(usuario.getContaAtiva()) || !Boolean.TRUE.equals(usuario.getContaNaoBloqueada())){
            throw new RegraNegocioException("A conta não está disponivel para está operação.");
        }

        if(!passwordEncoder.matches(senhaAtual, usuario.getHashSenha())){
            throw  new RegraNegocioException("A senha atual está incorreta.");
        }
        if (passwordEncoder.matches(novaSenha, usuario.getHashSenha())){
            throw new RegraNegocioException("A nova senha deve ser diferente da senha atual.");
        }

        usuario.setHashSenha(passwordEncoder.encode(novaSenha));
        usuario.setAlteracaoSenhaObrigatoria(false);

        usuarioRepository.save(usuario);

        String token = jwtService.gerarToken(usuario);

        Set<String> papeis = usuario.getPapeis().stream()
                .map(papel -> papel.getNome())
                .collect(Collectors.toSet());

        return new LoginResponse(
                token,
                "Bearer",
                propriedades.getExpiracao(),
                false,
                papeis);
    }

    private ResponseStatusException credenciaisInvalidas() {
        return  new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Credencias inválidas ou conta indisponivel"
        );
    }
}
