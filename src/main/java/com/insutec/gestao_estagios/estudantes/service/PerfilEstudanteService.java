package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.estudantes.dto.EstadoCv;
import com.insutec.gestao_estagios.estudantes.dto.AreaResumo;
import com.insutec.gestao_estagios.estudantes.entity.AreaInteresse;
import com.insutec.gestao_estagios.estudantes.repository.AreaInteresseRepository;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarPerfilRequest;
import com.insutec.gestao_estagios.estudantes.dto.CursoResumo;
import com.insutec.gestao_estagios.estudantes.dto.IdiomaRequest;
import com.insutec.gestao_estagios.estudantes.dto.IdiomaResponse;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteIdioma;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class PerfilEstudanteService {

    private final EstudanteAtual estudanteAtual;
    private final EstudanteRepository estudanteRepository;
    private final DocumentacaoService documentacaoService;
    private final EstudanteCompetenciaService competenciaService;
    private final MarcadorVetores marcador;
    private final AreaInteresseRepository areas;

    public PerfilEstudanteService(EstudanteAtual estudanteAtual,
                                  EstudanteRepository estudanteRepository,
                                  DocumentacaoService documentacaoService,
                                  EstudanteCompetenciaService competenciaService,
                                  MarcadorVetores marcador,
                                  AreaInteresseRepository areas) {
        this.areas = areas;
        this.estudanteAtual = estudanteAtual;
        this.estudanteRepository = estudanteRepository;
        this.documentacaoService = documentacaoService;
        this.competenciaService = competenciaService;
        this.marcador = marcador;
    }

    @Transactional(readOnly = true)
    public PerfilEstudanteResponse obterMeu(Authentication autenticacao) {
        return converter(estudanteAtual.obter(autenticacao));
    }

    @Transactional(readOnly = true)
    public PerfilEstudanteResponse obterDoEstudante(Long id) {
        return converter(estudanteRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudante não encontrado.")));
    }

    @Transactional
    public PerfilEstudanteResponse atualizarMeu(Authentication autenticacao, AtualizarPerfilRequest request) {
        Estudante estudante = estudanteAtual.obter(autenticacao);

        String linkedin = link(request.linkedinUrl(), "LinkedIn");
        String github = link(request.githubUrl(), "GitHub");
        Map<String, IdiomaRequest> idiomas = idiomasSemRepetidos(request.idiomas());

        estudante.setResumo(opcional(request.resumo()));
        estudante.setLocalizacao(opcional(request.localizacao()));
        estudante.setDisponibilidade(request.disponibilidade());
        estudante.setAceitaDeslocar(Boolean.TRUE.equals(request.aceitaDeslocar()));
        estudante.setLinkedinUrl(linkedin);
        estudante.setGithubUrl(github);
        substituirIdiomas(estudante, idiomas);
        boolean areasMudaram = substituirAreas(estudante, request.areasInteresse());

        estudanteRepository.save(estudante);
        marcador.estudante(estudante.getId());
        if (areasMudaram) {
            // O vetor das áreas, quando fica pronto, recalcula as candidaturas (ProcessadorVetores).
            marcador.interesses(estudante.getId());
        }
        return converter(estudante);
    }

    /** Chave: idioma em minúsculas; valor: pedido com o idioma já sem espaços extra. */
    private static Map<String, IdiomaRequest> idiomasSemRepetidos(List<IdiomaRequest> pedidos) {
        Map<String, IdiomaRequest> porChave = new LinkedHashMap<>();
        if (pedidos == null) {
            return porChave;
        }
        for (IdiomaRequest pedido : pedidos) {
            String idioma = pedido.idioma().trim();
            if (porChave.putIfAbsent(idioma.toLowerCase(Locale.ROOT),
                    new IdiomaRequest(idioma, pedido.nivel())) != null) {
                throw new RegraNegocioException("O idioma \"" + idioma + "\" está repetido.");
            }
        }
        return porChave;
    }

    // Atualiza no sítio os idiomas que se mantêm (mesma chave primária),
    // para o Hibernate não inserir antes de apagar.
    private static void substituirIdiomas(Estudante estudante, Map<String, IdiomaRequest> pedidos) {
        Map<String, IdiomaRequest> porNomeExato = new LinkedHashMap<>();
        pedidos.values().forEach(p -> porNomeExato.put(p.idioma(), p));

        estudante.getIdiomas().removeIf(ei -> !porNomeExato.containsKey(ei.getIdioma()));
        for (EstudanteIdioma existente : estudante.getIdiomas()) {
            existente.setNivel(porNomeExato.remove(existente.getIdioma()).nivel());
        }
        porNomeExato.values().forEach(p -> estudante.getIdiomas()
                .add(new EstudanteIdioma(estudante, p.idioma(), p.nivel())));
    }

    /** null = não mexe. Devolve se a escolha mudou. */
    private boolean substituirAreas(Estudante estudante, List<Long> ids) {
        if (ids == null) {
            return false;
        }
        Set<AreaInteresse> novas = new HashSet<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            novas.add(areas.findById(id)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Área de interesse não encontrada.")));
        }
        Set<Long> antes = estudante.getAreasInteresse().stream().map(AreaInteresse::getId).collect(Collectors.toSet());
        Set<Long> depois = novas.stream().map(AreaInteresse::getId).collect(Collectors.toSet());
        if (antes.equals(depois)) {
            return false;
        }
        estudante.getAreasInteresse().clear();
        estudante.getAreasInteresse().addAll(novas);
        return true;
    }

    private static String link(String url, String nome) {
        String valor = opcional(url);
        if (valor != null && !valor.startsWith("https://")) {
            throw new RegraNegocioException("O link do " + nome + " deve começar por https://.");
        }
        return valor;
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private PerfilEstudanteResponse converter(Estudante e) {
        SituacaoDocumental documentacao = documentacaoService.situacao(e.getId());
        List<IdiomaResponse> idiomas = e.getIdiomas().stream()
                .map(i -> new IdiomaResponse(i.getIdioma(), i.getNivel()))
                .sorted(Comparator.comparing(IdiomaResponse::idioma))
                .toList();

        return new PerfilEstudanteResponse(
                e.getId(),
                e.getUsuario().getNomeCompleto(),
                e.getUsuario().getEmail(),
                e.getNumeroEstudante(),
                e.getCurso() == null ? null : new CursoResumo(e.getCurso().getId(), e.getCurso().getNome()),
                e.getAnoCurricular(),
                e.getResumo(),
                e.getLocalizacao(),
                e.getDisponibilidade(),
                e.isAceitaDeslocar(),
                e.getLinkedinUrl(),
                e.getGithubUrl(),
                idiomas,
                competenciaService.listar(e),
                FicheiroResponse.de(e.getCv()),
                documentacao,
                CalculadoraCompletude.calcular(e, documentacao),
                e.getTurma(),
                e.getTurno() == null ? null : e.getTurno().name(),
                e.getAreasInteresse().stream()
                        .map(a -> new AreaResumo(a.getId(), a.getNome()))
                        .sorted(Comparator.comparing(AreaResumo::nome))
                        .toList(),
                EstadoCv.de(e));
    }
}
