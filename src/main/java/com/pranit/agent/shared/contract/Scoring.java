package com.pranit.agent.shared.contract;

import com.pranit.agent.shared.model.ReviewQuestion;

@FunctionalInterface
public interface Scoring<T, S> {

    S evaluate(T evidence, ReviewQuestion question);
}
