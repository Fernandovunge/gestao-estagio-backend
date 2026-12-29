package com.insutec.gestao_estagios.shared.armazenamento;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Year;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Guarda os ficheiros no disco (em app.storage.dir) e os metadados na
 * tabela ficheiro. O disco acompanha a transação: um ficheiro novo é
 * removido se houver rollback, e um ficheiro apagado só sai do disco
 * depois do commit.
 */
@Component
public class ArmazenamentoFicheiros {

    private static final Logger log = LoggerFactory.getLogger(ArmazenamentoFicheiros.class);
    private static final Pattern PASTA_VALIDA = Pattern.compile("^[a-z]+$");

    private final Path raiz;
    private final FicheiroRepository ficheiroRepository;

    public ArmazenamentoFicheiros(@Value("${app.storage.dir}") String raiz,
                                  FicheiroRepository ficheiroRepository) {
        this.raiz = Path.of(raiz).toAbsolutePath().normalize();
        this.ficheiroRepository = ficheiroRepository;
    }

    /** CV e documentos: até 5 MB. */
    public static final long LIMITE_PADRAO_BYTES = 5L * 1024 * 1024;
    /** Relatório de estágio (Fase 5B): até 10 MB, que é também o limite do pedido HTTP. */
    public static final long LIMITE_RELATORIO_BYTES = 10L * 1024 * 1024;

    public Ficheiro guardarPdf(MultipartFile ficheiro, String pasta, Usuario dono) {
        return guardarPdf(ficheiro, pasta, dono, LIMITE_PADRAO_BYTES);
    }

    public Ficheiro guardarPdf(MultipartFile ficheiro, String pasta, Usuario dono, long limiteBytes) {
        exigirTamanho(ficheiro, limiteBytes);
        ValidadorPdf.validar(ficheiro);
        return guardar(ficheiro, pasta, dono, limiteBytes, ValidadorDocumento.PDF, ".pdf");
    }

    /** PDF ou Word (.docx), até 10 MB (documentos de apoio). */
    public Ficheiro guardarDocumento(MultipartFile ficheiro, String pasta, Usuario dono) {
        exigirTamanho(ficheiro, LIMITE_RELATORIO_BYTES);
        String tipo = ValidadorDocumento.tipo(ficheiro);
        String extensao = ValidadorDocumento.PDF.equals(tipo) ? ".pdf" : ".docx";
        return guardar(ficheiro, pasta, dono, LIMITE_RELATORIO_BYTES, tipo, extensao);
    }

    /**
     * Uma imagem PNG (assinatura, carimbo), decidida pelos primeiros bytes, até {@code limiteBytes};
     * outro formato → 422 com {@code mensagemSeNaoPng}.
     */
    public Ficheiro guardarPng(MultipartFile ficheiro, String pasta, Usuario dono, long limiteBytes, String mensagemSeNaoPng) {
        if (ficheiro == null || ficheiro.isEmpty()) {
            throw new RegraNegocioException("O ficheiro está vazio.");
        }
        byte[] inicio;
        try (InputStream entrada = ficheiro.getInputStream()) {
            inicio = entrada.readNBytes(8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!comeca(inicio, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            throw new RegraNegocioException(mensagemSeNaoPng);
        }
        return guardar(ficheiro, pasta, dono, limiteBytes, "image/png", ".png");
    }

    /**
     * Uma imagem PNG ou JPEG (o logótipo), decidida pelos primeiros bytes, até {@code limiteBytes};
     * outro formato → 422 com {@code mensagemSeNaoImagem}.
     */
    public Ficheiro guardarImagem(MultipartFile ficheiro, String pasta, Usuario dono, long limiteBytes, String mensagemSeNaoImagem) {
        if (ficheiro == null || ficheiro.isEmpty()) {
            throw new RegraNegocioException("O ficheiro está vazio.");
        }
        byte[] inicio;
        try (InputStream entrada = ficheiro.getInputStream()) {
            inicio = entrada.readNBytes(8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String tipo = TipoImagem.mime(inicio);
        if (tipo == null) {
            throw new RegraNegocioException(mensagemSeNaoImagem);
        }
        return guardar(ficheiro, pasta, dono, limiteBytes, tipo, tipo.equals(TipoImagem.PNG) ? ".png" : ".jpg");
    }

    /** Um ficheiro gerado pelo sistema (ex.: o PDF de uma carta emitida), guardado como os enviados. */
    public Ficheiro guardarGerado(byte[] conteudo, String nomeOriginal, String pasta, Usuario dono, String tipoConteudo, String extensao) {
        return guardar(new Gerado(conteudo, nomeOriginal, tipoConteudo), pasta, dono, Long.MAX_VALUE, tipoConteudo, extensao);
    }

    /** Os bytes do ficheiro, para os juntar a outro documento (ex.: a assinatura e o carimbo na carta). */
    public byte[] bytes(Ficheiro ficheiro) {
        try (InputStream entrada = ler(ficheiro).getInputStream()) {
            return entrada.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record Gerado(byte[] conteudo, String nome, String tipo) implements MultipartFile {
        @Override public String getName() { return "ficheiro"; }
        @Override public String getOriginalFilename() { return nome; }
        @Override public String getContentType() { return tipo; }
        @Override public boolean isEmpty() { return conteudo.length == 0; }
        @Override public long getSize() { return conteudo.length; }
        @Override public byte[] getBytes() { return conteudo; }
        @Override public InputStream getInputStream() { return new java.io.ByteArrayInputStream(conteudo); }
        @Override public void transferTo(java.io.File destino) throws IOException { Files.write(destino.toPath(), conteudo); }
    }

    /** Prova de uma atividade: PDF, PNG ou JPEG (decidido pelos primeiros bytes), até 10 MB. */
    public Ficheiro guardarProva(MultipartFile ficheiro, String pasta, Usuario dono) {
        if (ficheiro == null || ficheiro.isEmpty()) {
            throw new RegraNegocioException("O ficheiro está vazio.");
        }
        byte[] inicio;
        try (InputStream entrada = ficheiro.getInputStream()) {
            inicio = entrada.readNBytes(8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (comeca(inicio, '%', 'P', 'D', 'F')) {
            exigirTamanho(ficheiro, LIMITE_RELATORIO_BYTES);
            ValidadorPdf.validarEstrutura(ficheiro);
            return guardar(ficheiro, pasta, dono, LIMITE_RELATORIO_BYTES, ValidadorDocumento.PDF, ".pdf");
        }
        if (comeca(inicio, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return guardar(ficheiro, pasta, dono, LIMITE_RELATORIO_BYTES, "image/png", ".png");
        }
        if (comeca(inicio, 0xFF, 0xD8, 0xFF)) {
            return guardar(ficheiro, pasta, dono, LIMITE_RELATORIO_BYTES, "image/jpeg", ".jpg");
        }
        throw new RegraNegocioException("O anexo deve ser PDF, PNG ou JPEG.");
    }

    private static boolean comeca(byte[] dados, int... esperado) {
        if (dados.length < esperado.length) {
            return false;
        }
        for (int i = 0; i < esperado.length; i++) {
            if ((dados[i] & 0xFF) != esperado[i]) {
                return false;
            }
        }
        return true;
    }

    /** O tamanho vem antes de abrir o PDF: é mais barato e dá a mensagem certa. */
    private static void exigirTamanho(MultipartFile ficheiro, long limiteBytes) {
        if (ficheiro != null && ficheiro.getSize() > limiteBytes) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE,
                    "O ficheiro excede o limite de " + (limiteBytes / (1024 * 1024)) + " MB.");
        }
    }

    private Ficheiro guardar(MultipartFile ficheiro, String pasta, Usuario dono, long limiteBytes,
                             String tipoConteudo, String extensao) {
        if (ficheiro.getSize() > limiteBytes) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE,
                    "O ficheiro excede o limite de " + (limiteBytes / (1024 * 1024)) + " MB.");
        }

        if (!PASTA_VALIDA.matcher(pasta).matches()) {
            throw new RegraNegocioException("Pasta de armazenamento inválida.");
        }

        String relativo = pasta + "/" + Year.now() + "/" + UUID.randomUUID() + extensao;
        Path destino = resolver(relativo);
        String hash = gravar(ficheiro, destino);

        aoReverter(() -> apagarDoDisco(destino));

        Ficheiro registo = new Ficheiro();
        registo.setNomeOriginal(nomeOriginal(ficheiro));
        registo.setTipoConteudo(tipoConteudo);
        registo.setTamanhoBytes(ficheiro.getSize());
        registo.setHashSha256(hash);
        registo.setCaminhoRelativo(relativo);
        registo.setDono(dono);
        return ficheiroRepository.save(registo);
    }

    public void apagar(Ficheiro ficheiro) {
        Path caminho = resolver(ficheiro.getCaminhoRelativo());
        ficheiroRepository.delete(ficheiro);
        depoisDoCommit(() -> apagarDoDisco(caminho));
    }

    public Resource ler(Ficheiro ficheiro) {
        Path caminho = resolver(ficheiro.getCaminhoRelativo());
        if (!Files.isReadable(caminho)) {
            throw new RecursoNaoEncontradoException(
                    "O ficheiro não foi encontrado no armazenamento.");
        }
        return new FileSystemResource(caminho);
    }

    private Path resolver(String relativo) {
        Path caminho = raiz.resolve(relativo).normalize();
        if (!caminho.startsWith(raiz)) {
            throw new RegraNegocioException("Pasta de armazenamento inválida.");
        }
        return caminho;
    }

    private static String gravar(MultipartFile ficheiro, Path destino) {
        try {
            Files.createDirectories(destino.getParent());
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            try (InputStream entrada = new DigestInputStream(ficheiro.getInputStream(), sha256)) {
                Files.copy(entrada, destino, StandardCopyOption.REPLACE_EXISTING);
            }
            return HexFormat.of().formatHex(sha256.digest());
        } catch (IOException ex) {
            throw new UncheckedIOException("Não foi possível guardar o ficheiro.", ex);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String nomeOriginal(MultipartFile ficheiro) {
        String nome = ficheiro.getOriginalFilename();
        if (nome == null || nome.isBlank()) {
            return "documento.pdf";
        }
        // Só o nome, sem pastas que o browser possa ter enviado.
        String simples = Path.of(nome.replace('\\', '/')).getFileName().toString();
        return simples.length() > 255 ? simples.substring(simples.length() - 255) : simples;
    }

    private static void apagarDoDisco(Path caminho) {
        try {
            Files.deleteIfExists(caminho);
        } catch (IOException ex) {
            log.warn("Não foi possível apagar o ficheiro {}", caminho, ex);
        }
    }

    private static void aoReverter(Runnable tarefa) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int estado) {
                    if (estado == STATUS_ROLLED_BACK) {
                        tarefa.run();
                    }
                }
            });
        }
    }

    private static void depoisDoCommit(Runnable tarefa) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    tarefa.run();
                }
            });
        } else {
            tarefa.run();
        }
    }
}
