package cl.theseoulfood.theseoulfood.service;

import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ImagenStorageService {

    private static final Logger log = LoggerFactory.getLogger(ImagenStorageService.class);

    private static final Set<String> FORMATOS = Set.of("image/jpeg", "image/png", "image/webp");

    private final String apiKey;
    private final RestClient http;

    public ImagenStorageService(@Value("${imgbb.api-key:}") String apiKey) {
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.http = RestClient.builder()
            .baseUrl("https://api.imgbb.com")
            .build();
    }

    @SuppressWarnings("unchecked")
    public String guardar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debes enviar una imagen");
        }
        if (!FORMATOS.contains(archivo.getContentType())) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Formato no permitido. Usa JPG, PNG o WEBP");
        }
        if (apiKey.isBlank()) {
            log.error("Falta configurar la variable de entorno IMGBB_API_KEY o la propiedad imgbb.api-key");
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "El servidor no tiene configurada la API key de ImgBB");
        }
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("key", apiKey);
            form.add("image", Base64.getEncoder().encodeToString(archivo.getBytes()));

            Map<String, Object> resp = http.post()
                .uri("/1/upload")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);

            if (resp == null || !(resp.get("data") instanceof Map<?, ?> data)) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Respuesta inválida de ImgBB al subir la imagen");
            }
            Object url = data.get("url");
            if (!(url instanceof String urlStr) || urlStr.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "ImgBB no devolvió una URL de imagen válida");
            }
            return urlStr;
        } catch (RestClientResponseException e) {
            log.error("ImgBB respondió {}: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "ImgBB rechazó la subida (" + e.getStatusCode().value() + "). Revisa la API key del servidor");
        } catch (IOException | RestClientException | ClassCastException e) {
            log.error("No se pudo subir la imagen a ImgBB", e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "No se pudo subir la imagen a ImgBB");
        }
    }

    /** La API gratuita de ImgBB no permite borrar imágenes. */
    public void eliminar(String url) { }
}