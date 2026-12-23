package com.roomscanner.pp.common.architecture.fixture.bad.kafka;

import com.roomscanner.pp.common.architecture.fixture.feature.registration.SignupDao;
import com.roomscanner.pp.common.architecture.fixture.feature.registration.SignupRepository;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;

public final class RepositoryUsingListeners {

    private RepositoryUsingListeners() {
    }

    public static class MethodListener {
        private final SignupRepository repository;

        public MethodListener(SignupRepository repository) {
            this.repository = repository;
        }

        @KafkaListener(topics = "pp.signup")
        public void on(String message) {
            repository.count();
        }
    }

    @KafkaListener(topics = "pp.signup.events")
    public static class ClassListener {
        private final SignupDao dao;

        public ClassListener(SignupDao dao) {
            this.dao = dao;
        }

        @KafkaHandler
        public void on(String message) {
            dao.count();
        }
    }
}
