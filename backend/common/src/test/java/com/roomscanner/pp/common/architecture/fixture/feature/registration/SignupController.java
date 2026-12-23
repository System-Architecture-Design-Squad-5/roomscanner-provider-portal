package com.roomscanner.pp.common.architecture.fixture.feature.registration;

import org.springframework.web.bind.annotation.RestController;

/**
 * Violation outside the layer packages: a controller in a feature package that uses a Spring Data repository and a
 * {@code @Repository} class directly. LAYERS can't see it, because none of these classes is in a layer package.
 */
@RestController
public class SignupController {

    private final SignupRepository repository;
    private final SignupDao dao;

    public SignupController(SignupRepository repository, SignupDao dao) {
        this.repository = repository;
        this.dao = dao;
    }

    public long count() {
        return repository.count() + dao.count();
    }
}
