package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.ClienteIa;
import com.insutec.gestao_estagios.ia.cliente.IaIndisponivelException;
import com.insutec.gestao_estagios.ia.cliente.IaPedidoRejeitadoException;
import com.insutec.gestao_estagios.ia.cliente.RespostaCv;
import com.insutec.gestao_estagios.ia.cliente.RespostaVetores;
import com.insutec.gestao_estagios.ia.compatibilidade.ServicoCompatibilidade;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Trata um lote de vetores pendentes (spec da Fase 3, §3): extrai o texto do CV quando
 * mudou, compõe os textos, pede os vetores ao Python e recalcula as candidaturas ativas.
 * Se o Python estiver inacessível, a exceção desfaz a transação e nada conta como tentativa.
 */
@Service
public class ProcessadorVetores {

    static final int DIMENSAO = 384;
    private static final Duration ESPERA_BASE = Duration.ofSeconds(10);
    private static final Duration ESPERA_MAXIMA = Duration.ofMinutes(10);

    private final IaProperties propriedades;
    private final RepositorioVetores repositorio;
    private final ComposicaoTextos composicao;
    private final ClienteIa cliente;
    private final EstudanteRepository estudantes;
    private final VagaRepository vagas;
    private final CursoRepository cursos;
    private final FalhasService falhas;
    private final ArmazenamentoFicheiros armazenamento;
    private final ServicoCompatibilidade compatibilidade;
    private final ApplicationEventPublisher publicador;
    private final Clock relogio;

    public ProcessadorVetores(IaProperties propriedades, RepositorioVetores repositorio, ComposicaoTextos composicao,
                              ClienteIa cliente, EstudanteRepository estudantes, VagaRepository vagas,
                              CursoRepository cursos, ArmazenamentoFicheiros armazenamento,
                              ServicoCompatibilidade compatibilidade, FalhasService falhas,
                              ApplicationEventPublisher publicador, Clock relogio) {
        this.falhas = falhas;
        this.propriedades = propriedades;
        this.repositorio = repositorio;
        this.composicao = composicao;
        this.cliente = cliente;
        this.estudantes = estudantes;
        this.vagas = vagas;
        this.cursos = cursos;
        this.armazenamento = armazenamento;
        this.compatibilidade = compatibilidade;
        this.publicador = publicador;
        this.relogio = relogio;
    }

    private record PorCalcular(LinhaVetor linha, String texto, String hash) {
    }

    /**
     * Vetores de outro modelo (ex.: depois de mudar app.ia.modelo) voltam a pendentes.
     * Transação própria: fica gravado mesmo que o lote seguinte seja desfeito (Python em baixo).
     */
    @Transactional
    public void reverOutrosModelos() {
        repositorio.marcarOutrosModelosPendentes(propriedades.getModelo());
    }

    /** @return quantas linhas foram tratadas */
    @Transactional
    public int processarLote() {
        List<LinhaVetor> linhas = repositorio.reservarPendentes(propriedades.getLote());
        if (linhas.isEmpty()) {
            return 0;
        }

        List<PorCalcular> porCalcular = new ArrayList<>();
        List<LinhaVetor> prontas = new ArrayList<>();
        for (LinhaVetor linha : linhas) {
            Optional<String> texto = texto(linha);
            if (texto.isEmpty()) {
                repositorio.apagar(linha.tipo(), linha.entidadeId());
                continue;
            }
            String hash = ComposicaoTextos.hash(texto.get());
            if (texto.get().isBlank()) {
                repositorio.marcarSemTexto(linha.tipo(), linha.entidadeId(), hash);
                prontas.add(linha);
            } else if (hash.equals(linha.hashTexto()) && propriedades.getModelo().equals(linha.modelo())
                    && linha.temVetor()) {
                repositorio.marcarAtualizado(linha.tipo(), linha.entidadeId());
                prontas.add(linha);
            } else {
                porCalcular.add(new PorCalcular(linha, texto.get(), hash));
            }
        }

        if (!porCalcular.isEmpty()) {
            try {
                calcular(porCalcular);
                porCalcular.forEach(p -> prontas.add(p.linha()));
            } catch (IaPedidoRejeitadoException loteRecusado) {
                // Um texto recusado não pode prejudicar os outros: repete um a um e só conta a tentativa ao culpado.
                for (PorCalcular p : porCalcular) {
                    try {
                        calcular(List.of(p));
                        prontas.add(p.linha());
                    } catch (IaPedidoRejeitadoException e) {
                        registarFalha(p.linha(), "HTTP " + e.getStatus() + ": " + e.getMessage());
                    }
                }
            }
        }

        recalcularCandidaturas(prontas);
        return linhas.size();
    }

    /** Pede e grava os vetores; lança IaPedidoRejeitadoException se o Python recusar o pedido. */
    private void calcular(List<PorCalcular> porCalcular) {
        RespostaVetores resposta = cliente.vetores(porCalcular.stream().map(PorCalcular::texto).toList());

        if (!propriedades.getModelo().equals(resposta.modelo()) || resposta.dimensao() != DIMENSAO
                || resposta.vetores() == null || resposta.vetores().size() != porCalcular.size()) {
            throw new IllegalStateException("Resposta inesperada do serviço de IA: modelo " + resposta.modelo()
                    + ", dimensão " + resposta.dimensao() + " (esperado " + propriedades.getModelo() + ", "
                    + DIMENSAO + "). Nada foi gravado.");
        }

        for (int i = 0; i < porCalcular.size(); i++) {
            PorCalcular p = porCalcular.get(i);
            float[] vetor = resposta.vetores().get(i);
            if (vetor == null || vetor.length != DIMENSAO) {
                throw new IllegalStateException("Vetor com dimensão inesperada na posição " + i + ".");
            }
            repositorio.gravarVetor(p.linha().tipo(), p.linha().entidadeId(), vetor, resposta.modelo(), p.hash());
        }
    }

    private void registarFalha(LinhaVetor linha, String erro) {
        int tentativas = linha.tentativas() + 1;
        Duration espera = ESPERA_BASE.multipliedBy(1L << Math.min(tentativas, 20));
        if (espera.compareTo(ESPERA_MAXIMA) > 0) {
            espera = ESPERA_MAXIMA;
        }
        EstadoVetor estado = tentativas >= propriedades.getMaxTentativas() ? EstadoVetor.ERRO : EstadoVetor.PENDENTE;
        repositorio.registarFalha(linha.tipo(), linha.entidadeId(), tentativas,
                Instant.now(relogio).plus(espera), estado, erro);
        if (estado == EstadoVetor.ERRO) {
            falhas.registar(TipoFalha.IA_VETOR, linha.tipo().name().toLowerCase() + ":" + linha.entidadeId(),
                    descrever(linha.tipo(), linha.entidadeId()), erro);
        }
    }

    /** O que falhou, para o ADMIN: o nome do estudante, da vaga ou do curso; o id se já não existir. */
    String descrever(TipoVetor tipo, long id) {
        Optional<String> nome = switch (tipo) {
            case ESTUDANTE -> estudantes.findById(id).map(e -> "Vetor do estudante " + e.getUsuario().getNomeCompleto());
            case VAGA -> vagas.findById(id).map(v -> "Vetor da vaga «" + v.getTitulo() + "»");
            case VAGA_AREA -> vagas.findById(id).map(v -> "Vetor da área da vaga «" + v.getTitulo() + "»");
            case CURSO -> cursos.findById(id).map(c -> "Vetor do curso " + c.getNome());
            case INTERESSES -> estudantes.findById(id).map(e -> "Vetor dos interesses do estudante " + e.getUsuario().getNomeCompleto());
        };
        return nome.orElse("Vetor " + tipo + " #" + id);
    }

    private void recalcularCandidaturas(List<LinhaVetor> prontas) {
        Set<Long> estudantesTratados = new LinkedHashSet<>();
        Set<Long> vagasTratadas = new LinkedHashSet<>();
        for (LinhaVetor linha : prontas) {
            if (linha.tipo() == TipoVetor.ESTUDANTE || linha.tipo() == TipoVetor.INTERESSES) {
                estudantesTratados.add(linha.entidadeId());
            } else if (linha.tipo() == TipoVetor.VAGA) {
                vagasTratadas.add(linha.entidadeId());
            }
        }
        estudantesTratados.forEach(compatibilidade::atualizarCandidaturasDoEstudante);
        if (!estudantesTratados.isEmpty()) {
            // As páginas abertas destes estudantes atualizam-se (SinalCompatibilidade, depois de gravado).
            publicador.publishEvent(new CompatibilidadeRecalculada(Set.copyOf(estudantesTratados)));
        }
        vagasTratadas.forEach(compatibilidade::atualizarCandidaturasDaVaga);
    }

    /** Texto da entidade, ou vazio (Optional) se a entidade já não existe. */
    private Optional<String> texto(LinhaVetor linha) {
        long id = linha.entidadeId();
        return switch (linha.tipo()) {
            case ESTUDANTE -> estudantes.findById(id).map(e -> {
                atualizarTextoCv(e);
                return composicao.estudante(e);
            });
            case VAGA -> vagas.findById(id).map(composicao::vaga);
            case VAGA_AREA -> vagas.findById(id).map(composicao::area);
            case CURSO -> cursos.findById(id).map(composicao::curso);
            case INTERESSES -> estudantes.findById(id).map(composicao::interesses);
        };
    }

    /**
     * Extrai o texto do CV só quando o CV mudou desde a última extração. Um PDF que não parece um CV
     * (ex.: um orçamento) fica sem texto: não conta na compatibilidade, e o estudante é avisado no perfil.
     */
    private void atualizarTextoCv(Estudante e) {
        Ficheiro cv = e.getCv();
        if (cv == null) {
            e.setCvTexto(null);
            e.setCvTextoLegivel(null);
            e.setCvPareceCv(null);
            e.setCvTextoFicheiro(null);
            return;
        }
        Ficheiro extraido = e.getCvTextoFicheiro();
        if (extraido != null && Objects.equals(extraido.getId(), cv.getId())) {
            return;
        }
        try {
            RespostaCv r = cliente.textoCv(ler(cv), cv.getNomeOriginal());
            if (r.legivel() && r.pareceCv() == null) {
                // Serviço de IA anterior à verificação: o CV fica por ler (o vetor pendente) até ser atualizado.
                throw new IaIndisponivelException("O serviço de IA não verifica se o PDF é um CV: atualize e "
                        + "reinicie o gestao-estagios-ia.", null);
            }
            boolean pareceCv = r.legivel() && Boolean.TRUE.equals(r.pareceCv());
            e.setCvTexto(pareceCv ? semControlo(r.texto()) : null);
            e.setCvTextoLegivel(r.legivel());
            e.setCvPareceCv(r.legivel() ? pareceCv : null);
        } catch (IaPedidoRejeitadoException rejeitado) {
            e.setCvTexto(null);
            e.setCvTextoLegivel(false);
            e.setCvPareceCv(null);
        }
        e.setCvTextoFicheiro(cv);
    }

    /**
     * Tira os caracteres de controlo do texto extraído do PDF (fica \t, \n e \r). O PostgreSQL recusa \u0000
     * num texto: sem isto a gravação falhava, o lote era desfeito e o vetor do estudante ficava pendente para sempre.
     */
    static String semControlo(String texto) {
        return texto == null ? null : CONTROLO.matcher(texto).replaceAll("");
    }

    private static final java.util.regex.Pattern CONTROLO = java.util.regex.Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]");

    private byte[] ler(Ficheiro ficheiro) {
        try (InputStream in = armazenamento.ler(ficheiro).getInputStream()) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
