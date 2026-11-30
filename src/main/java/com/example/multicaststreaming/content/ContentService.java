package com.example.multicaststreaming.content;

import com.example.multicaststreaming.content.dto.ContentCreateRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ContentService {
    private final ContentRepository contentRepository;

    public ContentService(ContentRepository contentRepository) {
        this.contentRepository = contentRepository;
    }

    public List<Content> listAll() {
        return contentRepository.findAll();
    }

    @Transactional
    public Content create(ContentCreateRequest req) {
        Content c = new Content();
        c.setTitle(req.title());
        c.setFilepath(req.filepath());
        return contentRepository.save(c);
    }
}

