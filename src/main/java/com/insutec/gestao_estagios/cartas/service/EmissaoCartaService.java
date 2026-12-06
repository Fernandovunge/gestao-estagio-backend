package com.insutec.gestao_estagios.cartas.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoService;
import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.cartas.documento.DocumentoCarta;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.entity.CoordenadorCurso;
import com.insutec.gestao_estagios.cartas.entity.EstadoCarta;
import com.insutec.gestao_estagios.cartas.entity.PedidoCarta;
import com.insutec.gestao_estagios.cartas.modelo.DadosCarta;
import com.insutec.gestao_estagios.cartas.repository.CartaNumeracaoRepository;
import com.insutec.gestao_estagios.cartas.repository.CoordenadorCursoRepository;
import com.insutec.gestao_estagios.cartas.repository.PedidoCartaRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.ModeloEmail;
import com.insutec.gestao_estagios.relatorios.documento.DocumentoEmpresa;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A assinatura e o que vem depois (spec 2026-12-06, secção 5): o coordenador do curso assina (gera, sela e guarda o
 * PDF, com número e código) ou devolve; a Coordenação de Estágios anula; quem pode descarrega o PDF guardado.
 */
@Service
public class EmissaoCartaService {

    /** Sem 0/O nem 1/I, para se ler e escrever sem enganos. */
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final PedidoCartaRepository repositorio;
    private final CoordenadorCursoRepository coordenadores;
    private final PedidoCartaService pedidos;
    private final CartaConfiguracaoService configuracao;
    private final DocumentoCarta documento;
    private final SeloPdf selo;
    private final ArmazenamentoFicheiros armazenamento;
    private final AnoLetivoService anosLetivos;
    private final AvaliacaoProperties avaliacao;
    private final CartaNumeracaoRepository numeracao;
    private final ModeloEmail modeloEmail;
    private final AvisosCarta avisos;
    private final UsuarioAtual usuarioAtual;
    private final Clock relogio;

    public EmissaoCartaService(PedidoCartaRepository repositorio, CoordenadorCursoRepository coordenadores, PedidoCartaService pedidos,
                               CartaConfiguracaoService configuracao, DocumentoCarta documento, SeloPdf selo,
                               ArmazenamentoFicheiros armazenamento, AnoLetivoService anosLetivos, AvaliacaoProperties avaliacao,
                               CartaNumeracaoRepository numeracao, ModeloEmail modeloEmail, AvisosCarta avisos, UsuarioAtual usuarioAtual,
                               Clock relogio) {
        this.repositorio = repositorio;
        this.coordenadores = coordenadores;
        this.pedidos = pedidos;
        this.configuracao = configuracao;
        this.documento = documento;
        this.selo = selo;
        this.armazenamento = armazenamento;
        this.anosLetivos = anosLetivos;
        this.avaliacao = avaliacao;
        this.numeracao = numeracao;
        this.modeloEmail = modeloEmail;
        this.avisos = avisos;
        this.usuarioAtual = usuarioAtual;
        this.relogio = relogio;
    }

    // --- Coordenador do curso ------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<PedidoCartaResponse> paraAssinar(Authentication autor) {
        CoordenadorCurso c = proprio(autor);
        return repositorio.dosCursos(cursos(c), EnumSet.of(EstadoCarta.PARA_ASSINATURA)).stream().map(PedidoCartaResponse::de).toList();
    }

    /** As que este coordenador assinou (emitidas e anuladas), das mais recentes para as mais antigas. */
    @Transactional(readOnly = true)
    public List<PedidoCartaResponse> assinadas(Authentication autor) {
        CoordenadorCurso c = proprio(autor);
        return repositorio.dosCursos(cursos(c), EnumSet.of(EstadoCarta.EMITIDA, EstadoCarta.ANULADA)).stream()
                .filter(p -> p.getAssinadoPor() != null && p.getAssinadoPor().getId().equals(c.getId()))
                .sorted((a, b) -> b.getAssinadoEm().compareTo(a.getAssinadoEm())).map(PedidoCartaResponse::de).toList();
    }

    /** A carta como vai ficar, sem número nem código (gerados ao assinar). */
    @Transactional(readOnly = true)
    public byte[] preVisualizacao(Long id, Authentication autor) {
        CoordenadorCurso c = proprio(autor);
        PedidoCarta p = doCoordenador(id, c);
        return documento.pdf(dados(p, c, "—", "(gerado ao assinar)", modeloEmail.urlFrontend() + "/verificar-carta"));
    }

    @Transactional
    public PedidoCartaResponse assinar(Long id, Authentication autor) {
        CoordenadorCurso c = proprio(autor);
        PedidoCarta p = doCoordenador(id, c);
        if (p.getEstado() != EstadoCarta.PARA_ASSINATURA) {
            throw new RegraNegocioException("Esta carta já não está para assinar.");
        }
        if (c.getAssinatura() == null) {
            throw new RegraNegocioException("Carregue a sua assinatura antes de assinar.");
        }
        Estudante e = p.getEstudante();
        AnoLetivo ano = anosLetivos.ativo(e.getInstituicao().getId())
                .orElseThrow(() -> new RegraNegocioException("Não há ano letivo ativo."));
        LocalDate hoje = Formatos.dia(relogio.instant());
        String numero = String.format("CE-%d-%04d", hoje.getYear(), numeracao.proximo(hoje.getYear()));
        String codigo = novoCodigo();
        byte[] pdf = selo.selar(documento.pdf(dados(p, c, numero, codigo, url(codigo))));

        p.setAssinadoPor(c);
        p.setAssinadoEm(relogio.instant());
        p.setEstudanteNome(e.getUsuario().getNomeCompleto());
        p.setCursoNome(e.getCurso().getNome());
        p.setSignatarioTitulo(c.getTitulo());
        p.setSignatarioNome(c.getUsuario().getNomeCompleto());
        p.setSignatarioCargo(c.getCargo());
        p.setNumero(numero);
        p.setCodigo(codigo);
        p.setAnoLetivo(ano);
        p.setValidaAte(ano.getFim());
        p.setPdf(armazenamento.guardarGerado(pdf, nomeFicheiro(p), "cartas", e.getUsuario(), "application/pdf", ".pdf"));
        pedidos.mudar(p, EstadoCarta.EMITIDA);
        avisos.aoEstudante(p, TipoNotificacao.CARTA_EMITIDA, "Carta de estágio emitida",
                "A carta n.º " + numero + " para a " + p.getEntidade() + " está pronta. Segue em anexo no email e pode descarregá-la no sistema.",
                c.getId());
        return PedidoCartaResponse.de(p);
    }

    @Transactional
    public PedidoCartaResponse devolver(Long id, String motivo, Authentication autor) {
        CoordenadorCurso c = proprio(autor);
        PedidoCarta p = doCoordenador(id, c);
        if (p.getEstado() != EstadoCarta.PARA_ASSINATURA) {
            throw new RegraNegocioException("Esta carta já não está para assinar.");
        }
        p.setMotivo(motivo.trim());
        pedidos.mudar(p, EstadoCarta.PEDIDA);
        avisos.devolvida(p, c.getId());
        return PedidoCartaResponse.de(p);
    }

    // --- Coordenação de Estágios ---------------------------------------------------------------------------------

    @Transactional
    public PedidoCartaResponse anular(Long id, String motivo, Authentication autor) {
        PedidoCarta p = pedidos.daInstituicao(id, autor);
        if (p.getEstado() != EstadoCarta.EMITIDA) {
            throw new RegraNegocioException("Só se anula uma carta emitida.");
        }
        p.setMotivo(motivo.trim());
        p.setAnuladoPor(usuarioAtual.usuario(autor));
        p.setAnuladoEm(relogio.instant());
        pedidos.mudar(p, EstadoCarta.ANULADA);
        avisos.aoEstudante(p, TipoNotificacao.CARTA_ANULADA, "Carta de estágio anulada",
                "A carta n.º " + p.getNumero() + " para a " + p.getEntidade() + " foi anulada: " + p.getMotivo(), usuarioAtual.id(autor));
        return PedidoCartaResponse.de(p);
    }

    // --- PDF -----------------------------------------------------------------------------------------------------

    /** O PDF guardado, para o estudante dono, a coordenação da instituição ou o coordenador do curso. */
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> pdf(Long id, Authentication autor) {
        PedidoCarta p = visivel(id, autor);
        if (p.getPdf() == null) {
            throw new RegraNegocioException("A carta ainda não foi emitida.");
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nomeFicheiro(p), StandardCharsets.UTF_8)
                        .build().toString())
                .body(armazenamento.bytes(p.getPdf()));
    }

    /** Os bytes do PDF emitido (para o email). */
    @Transactional(readOnly = true)
    public byte[] bytes(PedidoCarta p) {
        return armazenamento.bytes(p.getPdf());
    }

    public static String nomeFicheiro(PedidoCarta p) {
        return "Carta_de_Estagio_" + DocumentoEmpresa.saneado(p.getEntidade()) + "_" + p.getNumero() + ".pdf";
    }

    // --- Auxiliares ----------------------------------------------------------------------------------------------

    private PedidoCarta visivel(Long id, Authentication autor) {
        PedidoCarta p = repositorio.findById(id).orElseThrow(EmissaoCartaService::naoEncontrado);
        Long quem = usuarioAtual.id(autor);
        boolean pode;
        if (UsuarioAtual.temPapel(autor, "ESTUDANTE")) {
            pode = p.getEstudante().getId().equals(quem);
        } else if (UsuarioAtual.temPapel(autor, "INSTITUICAO")) {
            pode = Objects.equals(p.getEstudante().getInstituicao().getId(), usuarioAtual.usuario(autor).getInstituicao().getId());
        } else if (UsuarioAtual.temPapel(autor, CoordenadorCursoService.PAPEL)) {
            pode = coordenadores.findById(quem).map(c -> cursos(c).contains(p.getEstudante().getCurso().getId())).orElse(false);
        } else {
            pode = false;
        }
        if (!pode) {
            throw naoEncontrado();
        }
        return p;
    }

    private DadosCarta dados(PedidoCarta p, CoordenadorCurso c, String numero, String codigo, String url) {
        Estudante e = p.getEstudante();
        var inst = e.getInstituicao();
        byte[][] imagens = configuracao.imagens(inst.getId());
        Map<String, String> campos = Map.of(
                "curso", e.getCurso().getNome(),
                "estudante", e.getUsuario().getNomeCompleto(),
                "numero_estudante", e.getNumeroEstudante() == null ? "—" : e.getNumeroEstudante(),
                "duracao_horas", String.valueOf(avaliacao.getHorasMinimas()),
                "orientador", p.getOrientador().getUsuario().getNomeCompleto(),
                "email_orientador", p.getOrientador().getUsuario().getEmail(),
                "entidade", p.getEntidade(),
                "destinatario", p.getDestinatario(),
                "instituicao", CartaConfiguracaoService.nomeInstituicao(inst));
        return new DadosCarta(p.getEntidade(), p.getDestinatario(), Formatos.dia(relogio.instant()),
                CartaConfiguracaoService.preencher(configuracao.texto(inst.getId()), campos), c.getTitulo(), c.getUsuario().getNomeCompleto(),
                c.getCargo(), c.getAssinatura() == null ? null : armazenamento.bytes(c.getAssinatura()), imagens[0], imagens[1], inst.getNome(),
                numero, codigo, url);
    }

    private String url(String codigo) {
        return modeloEmail.urlFrontend() + "/verificar-carta/" + codigo;
    }

    private String novoCodigo() {
        String codigo;
        do {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                if (i > 0 && i % 4 == 0) s.append('-');
                s.append(ALFABETO.charAt(ALEATORIO.nextInt(ALFABETO.length())));
            }
            codigo = s.toString();
        } while (repositorio.findByCodigo(codigo).isPresent());
        return codigo;
    }

    private CoordenadorCurso proprio(Authentication autor) {
        return coordenadores.findById(usuarioAtual.id(autor))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Coordenador de curso não encontrado."));
    }

    private PedidoCarta doCoordenador(Long id, CoordenadorCurso c) {
        return repositorio.findById(id).filter(p -> cursos(c).contains(p.getEstudante().getCurso().getId()))
                .orElseThrow(EmissaoCartaService::naoEncontrado);
    }

    private static Set<Long> cursos(CoordenadorCurso c) {
        return c.getCursos().stream().map(k -> k.getId()).collect(java.util.stream.Collectors.toSet());
    }

    private static RecursoNaoEncontradoException naoEncontrado() {
        return new RecursoNaoEncontradoException("Pedido de carta não encontrado.");
    }
}
