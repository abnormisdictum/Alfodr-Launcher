#pragma once

#include <cstdio>
#include <string>
#include <vector>

#include "llama-cpp.h"

// One search model, read from a GGUF file. It turns a text into numbers that lie close together for texts that mean the same.
class Reader {
public:
    explicit Reader(FILE * file);

    std::vector<float> meaning(const std::string & text);

private:
    std::vector<llama_token> tokens_of(const std::string & text) const;
    void take_in(const std::vector<llama_token> & tokens);

    llama_model_ptr model;
    llama_context_ptr context;
    llama_batch_ext_ptr batch;
};
