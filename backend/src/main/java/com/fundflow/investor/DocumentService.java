package com.fundflow.investor;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import com.fundflow.investor.dto.InvestorResponse.DocumentInfo;
import java.io.IOException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Applies the document policy inside the profile transaction. */
@Service
class DocumentService {
    record Download(String fileName, String contentType, byte[] content) {}

    private final DocumentRepository files;
    private final KycRules rules;

    DocumentService(DocumentRepository files, KycRules rules) {
        this.files = files;
        this.rules = rules;
    }

    List<DocumentInfo> list(Investor investor) {
        var saved = files.list(investor.getId());
        return rules.documents(investor.getInvestorType()).stream().map(doc -> saved.stream()
                .filter(file -> file.type().equals(doc.type())).findFirst()
                .map(file -> new DocumentInfo(doc.type(), doc.label(), file.fileName(), file.size(), file.uploadedAt()))
                .orElse(new DocumentInfo(doc.type(), doc.label(), null, null, null))).toList();
    }

    void checkSubmission(Investor investor) {
        var documents = list(investor);
        for (var document : documents) {
            if (document.fileName() == null) {
                throw invalid("Please upload " + document.label());
            }
        }
        files.removeOtherTypes(investor.getId(), documents.stream().map(DocumentInfo::type).toList());
    }

    Download read(UUID id, String type) {
        return files.read(id, type).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Document not found"));
    }

    void upload(Investor investor, String type, MultipartFile file) {
        if (rules.documents(investor.getInvestorType()).stream().noneMatch(doc -> doc.type().equals(type))) {
            throw invalid("Unknown document type");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw invalid("The file must be at most 5 MB");
        }
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank() || name.length() > 255) {
            throw invalid("Choose a file name of up to 255 characters");
        }
        name = name.replaceAll("[\\p{Cntrl}/\\\\]", "_");
        try {
            byte[] bytes = file.getBytes();
            files.save(investor.getId(), type, name, detect(bytes), bytes);
        } catch (IOException e) {
            throw invalid("Could not read the file");
        }
    }

    private static String detect(byte[] bytes) {
        String prefix = HexFormat.of().formatHex(bytes, 0, Math.min(8, bytes.length));
        if (prefix.startsWith("255044462d")) {
            return "application/pdf";
        }
        if (prefix.equals("89504e470d0a1a0a")) {
            return "image/png";
        }
        if (prefix.startsWith("ffd8ff")) {
            return "image/jpeg";
        }
        throw invalid("Choose a PDF, PNG or JPEG file");
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }
}
