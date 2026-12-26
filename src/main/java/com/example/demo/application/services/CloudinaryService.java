package com.example.demo.application.services;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.cloudinary.Transformation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
public class CloudinaryService {

    private final Cloudinary cloudinary;

    public CloudinaryService(
            @Value("${cloudinary.cloud-name}") String cloudName,
            @Value("${cloudinary.api-key}") String apiKey,
            @Value("${cloudinary.api-secret}") String apiSecret) {

        this.cloudinary = new Cloudinary(ObjectUtils.asMap(
                "cloud_name", cloudName,
                "api_key",    apiKey,
                "api_secret", apiSecret
        ));
    }

    /**
     * Sube una imagen a Cloudinary y devuelve la URL pública
     */
    public String uploadImage(MultipartFile file, String folder) throws IOException {
        Map<?, ?> result = cloudinary.uploader().upload(
                file.getBytes(),
                ObjectUtils.asMap(
                        "folder", folder,
                        "resource_type", "image"
                )
        );
        return (String) result.get("secure_url");
    }

    /** Igual que uploadImage, pero achica la imagen a maxWidth px de ancho (sin agrandarla) y la comprime. */
    public String uploadImage(MultipartFile file, String folder, int maxWidth) throws IOException {
        Map<?, ?> result = cloudinary.uploader().upload(
                file.getBytes(),
                ObjectUtils.asMap(
                        "folder", folder,
                        "resource_type", "image",
                        "transformation", new Transformation().width(maxWidth).crop("limit").quality("auto")
                )
        );
        return (String) result.get("secure_url");
    }

    /** Trae una imagen desde una URL https, la achica a maxWidth px y la guarda en nuestro Cloudinary. */
    public String uploadFromUrl(String url, String folder, int maxWidth) throws IOException {
        Map<?, ?> result = cloudinary.uploader().upload(
                url,
                ObjectUtils.asMap(
                        "folder", folder,
                        "resource_type", "image",
                        "transformation", new Transformation().width(maxWidth).crop("limit").quality("auto")
                )
        );
        return (String) result.get("secure_url");
    }

    /**
     * Sube un audio (mp3, ogg, wav, m4a) y devuelve la URL pública.
     * Cloudinary guarda los audios como recurso "video".
     */
    public String uploadAudio(MultipartFile file, String folder) throws IOException {
        Map<?, ?> result = cloudinary.uploader().upload(
                file.getBytes(),
                ObjectUtils.asMap(
                        "folder", folder,
                        "resource_type", "video"
                )
        );
        return (String) result.get("secure_url");
    }

    /**
     * Elimina una imagen de Cloudinary por su public_id
     */
    public void deleteImage(String imageUrl) throws IOException {
        // Extraer public_id de la URL
        if (imageUrl == null || imageUrl.isEmpty()) return;
        String publicId = extractPublicId(imageUrl);
        cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
    }

    /** Elimina un audio subido con uploadAudio. */
    public void deleteAudio(String audioUrl) throws IOException {
        if (audioUrl == null || audioUrl.isEmpty()) return;
        cloudinary.uploader().destroy(extractPublicId(audioUrl), ObjectUtils.asMap("resource_type", "video"));
    }

    private String extractPublicId(String url) {
        // URL formato: https://res.cloudinary.com/{cloud}/{image|video}/upload/v123/{carpeta}/{subcarpeta}/{id}.jpg
        // El public_id es todo lo que va después de "upload/" (sin la versión "v123/" ni la extensión),
        // así funciona con carpetas de cualquier profundidad (por ejemplo cinemarketer/juegos/tablero).
        int i = url.indexOf("/upload/");
        String resto = i >= 0 ? url.substring(i + "/upload/".length()) : url.substring(url.lastIndexOf('/') + 1);
        if (resto.matches("^v\\d+/.*")) resto = resto.substring(resto.indexOf('/') + 1);
        int punto = resto.lastIndexOf('.');
        return punto > 0 ? resto.substring(0, punto) : resto;
    }
}
