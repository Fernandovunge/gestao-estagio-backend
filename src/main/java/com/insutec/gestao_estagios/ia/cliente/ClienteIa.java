package com.insutec.gestao_estagios.ia.cliente;

import com.insutec.gestao_estagios.ia.IaProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/** Chamadas HTTP ao serviço Python (gestao-estagios-ia). */
@Component
public class ClienteIa {

    private static final String CABECALHO_CHAVE = "X-Chave-Servico";

    private final IaProperties propriedades;
    private final RestClient rest;
    private final RestClient restSaude;

    @Autowired
    public ClienteIa(IaProperties propriedades) {
        this(propriedades, cliente(propriedades, Duration.ofSeconds(propriedades.getTimeoutSegundos())),
                cliente(propriedades, Duration.ofSeconds(2)));
    }

    ClienteIa(IaProperties propriedades, RestClient rest, RestClient restSaude) {
        this.propriedades = propriedades;
        this.rest = rest;
        this.restSaude = restSaude;
    }

    private static RestClient cliente(IaProperties p, Duration tempo) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(tempo);
        return RestClient.builder().baseUrl(p.getUrl()).requestFactory(fabrica).build();
    }

    public RespostaVetores vetores(List<String> textos) {
        return chamar(() -> rest.post().uri("/v1/vetores")
                .header(CABECALHO_CHAVE, propriedades.getChave())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("textos", textos))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (pedido, resposta) -> {
                    throw erro(resposta.getStatusCode(), resposta.getBody().readAllBytes());
                })
                .body(RespostaVetores.class));
    }

    public RespostaCv textoCv(byte[] pdf, String nomeFicheiro) {
        MultiValueMap<String, Object> partes = new LinkedMultiValueMap<>();
        partes.add("ficheiro", new ByteArrayResource(pdf) {
            @Override
            public String getFilename() {
                return nomeFicheiro == null ? "cv.pdf" : nomeFicheiro;
            }
        });
        return chamar(() -> rest.post().uri("/v1/cv/texto")
                .header(CABECALHO_CHAVE, propriedades.getChave())
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(partes)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (pedido, resposta) -> {
                    throw erro(resposta.getStatusCode(), resposta.getBody().readAllBytes());
                })
                .body(RespostaCv.class));
    }

    /** Estado do serviço; vazio se não responder (em 2 s) ou responder com erro. */
    public Optional<RespostaSaude> saude() {
        try {
            return Optional.ofNullable(restSaude.get().uri("/v1/saude").retrieve().body(RespostaSaude.class));
        } catch (RestClientException e) {
            return Optional.empty();
        }
    }

    private static <T> T chamar(Supplier<T> chamada) {
        try {
            T resultado = chamada.get();
            if (resultado == null) {
                throw new IaIndisponivelException("Resposta vazia do serviço de IA.", null);
            }
            return resultado;
        } catch (ResourceAccessException e) {
            throw new IaIndisponivelException("Serviço de IA inacessível: " + e.getMessage(), e);
        }
    }

    private static RuntimeException erro(HttpStatusCode status, byte[] corpo) {
        String detalhe = new String(corpo, StandardCharsets.UTF_8);
        // Só estes dizem respeito aos dados enviados; 401/403/404… são problemas de configuração do serviço.
        int codigo = status.value();
        if (codigo == 400 || codigo == 413 || codigo == 422) {
            return new IaPedidoRejeitadoException(status.value(), detalhe);
        }
        return new IaIndisponivelException("Serviço de IA respondeu " + status.value() + ": " + detalhe, null);
    }
}
