package com.insutec.gestao_estagios.cartas.service;

import com.insutec.gestao_estagios.cartas.documento.DocumentoCarta;
import com.insutec.gestao_estagios.cartas.dto.CartaConfiguracaoResponse;
import com.insutec.gestao_estagios.cartas.entity.CartaConfiguracao;
import com.insutec.gestao_estagios.cartas.modelo.DadosCarta;
import com.insutec.gestao_estagios.cartas.repository.CartaConfiguracaoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.instituicao.service.LogotipoService;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.http.HttpStatus;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A configuração da carta de estágio (spec 2026-12-06, secção 6): o texto com campos e o carimbo.
 * O logótipo é o da instituição (Configuração › Identidade, {@link LogotipoService}).
 * Os parágrafos separam-se por uma linha em branco.
 */
@Service
public class CartaConfiguracaoService {

    /** Os campos que o texto pode usar, por esta ordem (a do formulário). */
    public static final List<String> CAMPOS = List.of("curso", "estudante", "numero_estudante", "duracao_horas", "orientador",
            "email_orientador", "entidade", "destinatario", "instituicao");

    /** O texto do modelo do INSUTEC, neutro quanto ao género. */
    public static final String TEXTO_INICIAL = """
            O Curso de {curso} do {instituicao} tem por objectivo principal formar profissionais habilitados a exercer a sua \
            actividade com rigor técnico e actualidade tecnológica, adequados à realidade do País.

            A sólida formação teórica e prática nas diferentes áreas do Curso permite aos estudantes o desenvolvimento das suas \
            capacidades e competências, proporcionando versatilidade e adaptação às condições do mercado de trabalho.

            De acordo com o plano de estudos, é necessário realizar um estágio académico, complementado com um Relatório de Estágio.

            Neste âmbito, vimos apresentar {estudante}, estudante matriculado(a) nesta Instituição com o nº {numero_estudante}.

            O INSUTEC solicita a V. Excelência a possibilidade de vaga para Estágio Académico Supervisionado, cuja duração deverá ser \
            de {duracao_horas} horas. A orientação académica do estágio fica a cargo de {orientador}, que poderá ser contactado(a) \
            por e-mail: {email_orientador}.

            Agradecemos antecipadamente, na certeza de que podemos contar com a vossa colaboração na formação de futuros \
            profissionais e para a evolução do País.""";

    private static final Pattern CAMPO = Pattern.compile("\\{([^{}]*)\\}");
    static final long LIMITE_IMAGEM = 1024 * 1024;

    private final CartaConfiguracaoRepository repositorio;
    private final ContaService contaService;
    private final UsuarioAtual usuarioAtual;
    private final ArmazenamentoFicheiros armazenamento;
    private final DocumentoCarta documento;
    private final Clock relogio;
    private final LogotipoService logotipo;

    public CartaConfiguracaoService(CartaConfiguracaoRepository repositorio, ContaService contaService, UsuarioAtual usuarioAtual,
                                    ArmazenamentoFicheiros armazenamento, DocumentoCarta documento, Clock relogio,
                                    LogotipoService logotipo) {
        this.repositorio = repositorio;
        this.contaService = contaService;
        this.usuarioAtual = usuarioAtual;
        this.armazenamento = armazenamento;
        this.documento = documento;
        this.relogio = relogio;
        this.logotipo = logotipo;
    }

    /** 400 com a lista dos válidos ao primeiro campo desconhecido. */
    public static void validar(String texto) {
        Matcher m = CAMPO.matcher(texto);
        while (m.find()) {
            if (!CAMPOS.contains(m.group(1))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Campo desconhecido: {" + m.group(1) + "}. Campos válidos: "
                        + String.join(", ", CAMPOS.stream().map(c -> "{" + c + "}").toList()) + ".");
            }
        }
    }

    /** O texto com os campos trocados pelos valores, partido em parágrafos (linha em branco). */
    public static List<String> preencher(String texto, Map<String, String> valores) {
        String cheio = CAMPO.matcher(texto).replaceAll(r -> Matcher.quoteReplacement(valores.getOrDefault(r.group(1), r.group())));
        return Arrays.stream(cheio.split("\\R\\s*\\R")).map(p -> p.replaceAll("\\s*\\R\\s*", " ").trim()).filter(p -> !p.isEmpty()).toList();
    }

    @Transactional(readOnly = true)
    public CartaConfiguracaoResponse obter(Authentication autor) {
        Instituicao inst = contaService.instituicaoDoAutor(autor);
        return resposta(repositorio.findById(inst.getId()).orElse(null), inst);
    }

    @Transactional
    public CartaConfiguracaoResponse gravarTexto(String texto, Authentication autor) {
        validar(texto);
        CartaConfiguracao c = daInstituicao(autor);
        c.setTexto(texto.trim());
        return resposta(c, contaService.instituicaoDoAutor(autor));
    }

    @Transactional
    public CartaConfiguracaoResponse guardarCarimbo(MultipartFile ficheiro, Authentication autor) {
        CartaConfiguracao c = daInstituicao(autor);
        c.setCarimbo(trocar(c.getCarimbo(), ficheiro, "O carimbo tem de ser uma imagem PNG.", autor));
        return resposta(c, contaService.instituicaoDoAutor(autor));
    }

    /** Tira o carimbo: as cartas emitidas a seguir saem sem ele; as já emitidas não mudam. */
    @Transactional
    public CartaConfiguracaoResponse removerCarimbo(Authentication autor) {
        CartaConfiguracao c = daInstituicao(autor);
        Ficheiro antigo = c.getCarimbo();
        c.setCarimbo(null);
        repositorio.saveAndFlush(c);
        if (antigo != null) {
            armazenamento.apagar(antigo);
        }
        return resposta(c, contaService.instituicaoDoAutor(autor));
    }

    /** O texto da instituição, ou o inicial se nunca foi gravado. */
    @Transactional(readOnly = true)
    public String texto(long instituicaoId) {
        return repositorio.findById(instituicaoId).map(CartaConfiguracao::getTexto).filter(t -> !t.isBlank()).orElse(TEXTO_INICIAL);
    }

    /** O carimbo e o logótipo da instituição, por esta ordem (nulos se não foram carregados). */
    @Transactional(readOnly = true)
    public byte[][] imagens(long instituicaoId) {
        byte[] carimbo = repositorio.findById(instituicaoId).map(CartaConfiguracao::getCarimbo).map(armazenamento::bytes).orElse(null);
        return new byte[][]{carimbo, logotipo.daInstituicao(instituicaoId)};
    }

    /** O carimbo da instituição da coordenação, para o mostrar no modelo; 404 se ainda não foi carregado (ou se pede outra imagem). */
    @Transactional(readOnly = true)
    public byte[] imagem(String tipo, Authentication autor) {
        if (!"carimbo".equals(tipo)) {
            throw new RecursoNaoEncontradoException("O logótipo muda-se em Configuração › Identidade.");
        }
        return repositorio.findById(contaService.instituicaoDoAutor(autor).getId())
                .map(CartaConfiguracao::getCarimbo).map(armazenamento::bytes)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ainda não carregou o carimbo."));
    }

    /** O carimbo da instituição de quem pede (o coordenador de curso vê-o junto da sua assinatura). */
    @Transactional(readOnly = true)
    public byte[] carimboDe(Authentication autor) {
        long instituicaoId = usuarioAtual.usuario(autor).getInstituicao().getId();
        return repositorio.findById(instituicaoId).map(CartaConfiguracao::getCarimbo).map(armazenamento::bytes)
                .orElseThrow(() -> new RecursoNaoEncontradoException("A coordenação ainda não carregou o carimbo."));
    }

    /** A carta com dados de exemplo, para a coordenação ver o texto e as imagens antes de as usar. */
    @Transactional(readOnly = true)
    public byte[] preVisualizacao(Authentication autor) {
        Instituicao inst = contaService.instituicaoDoAutor(autor);
        byte[][] imagens = imagens(inst.getId());
        Map<String, String> exemplo = Map.of("curso", "Nome do Curso", "estudante", "Nome do Estudante", "numero_estudante", "00000",
                "duracao_horas", "80", "orientador", "Nome do Orientador", "email_orientador", "orientador@insutec.ao",
                "entidade", "Nome da Entidade", "destinatario", "Departamento de Destino", "instituicao", nomeInstituicao(inst));
        return documento.pdf(new DadosCarta("Nome da Entidade", "Departamento de Destino", Formatos.dia(relogio.instant()),
                preencher(texto(inst.getId()), exemplo), "Título", "Nome do Coordenador", "Cargo do coordenador do curso", null,
                imagens[0], imagens[1], inst.getNome(), "MODELO", "SEM VALOR", "(endereço de verificação)"));
    }

    /** "Instituto … (INSUTEC)": o campo {instituicao}. */
    public static String nomeInstituicao(Instituicao i) {
        return i.getSigla() == null || i.getSigla().isBlank() ? i.getNome() : i.getNome() + " (" + i.getSigla() + ")";
    }

    private Ficheiro trocar(Ficheiro antigo, MultipartFile ficheiro, String mensagem, Authentication autor) {
        Ficheiro novo = armazenamento.guardarPng(ficheiro, "cartas", usuarioAtual.usuario(autor), LIMITE_IMAGEM, mensagem);
        if (antigo != null) {
            armazenamento.apagar(antigo);
        }
        return novo;
    }

    private CartaConfiguracao daInstituicao(Authentication autor) {
        long id = contaService.instituicaoDoAutor(autor).getId();
        CartaConfiguracao c = repositorio.findById(id).orElseGet(() -> {
            CartaConfiguracao n = new CartaConfiguracao();
            n.setInstituicaoId(id);
            return n;
        });
        c.setAtualizadoEm(relogio.instant());
        c.setAtualizadoPor(usuarioAtual.usuario(autor));
        return repositorio.save(c);
    }

    private static CartaConfiguracaoResponse resposta(CartaConfiguracao c, Instituicao inst) {
        List<String> campos = new ArrayList<>(CAMPOS.stream().map(x -> "{" + x + "}").toList());
        return new CartaConfiguracaoResponse(c == null || c.getTexto() == null ? TEXTO_INICIAL : c.getTexto(), campos,
                c != null && c.getCarimbo() != null, TEXTO_INICIAL, nomeInstituicao(inst));
    }
}
