#include "reader.h"

#include <stdexcept>

#include "common.h"

namespace {
constexpr int MOST_TOKENS = 1024; // more than a passage has; these models take all of a text at once
constexpr int THREADS = 4; // the fast cores of a phone

llama_model * load(FILE * file) {
    llama_backend_init();
    return llama_model_load_from_file_ptr(file, llama_model_default_params());
}

bool gives_one_meaning(const llama_context * context) {
    const auto pooling = llama_pooling_type(context);
    return pooling != LLAMA_POOLING_TYPE_NONE && pooling != LLAMA_POOLING_TYPE_RANK;
}
}

Reader::Reader(FILE * file) : model(load(file)) {
    if (!model) throw std::runtime_error("This file isn't a search model the launcher can use.");
    auto params = llama_context_default_params();
    params.n_ctx = MOST_TOKENS;
    params.n_batch = MOST_TOKENS;
    params.n_ubatch = MOST_TOKENS;
    params.n_threads = THREADS;
    params.n_threads_batch = THREADS;
    params.embeddings = true;
    context.reset(llama_init_from_model(model.get(), params));
    if (!context) throw std::runtime_error("The phone has too little free memory for this search model.");
    if (!gives_one_meaning(context.get())) throw std::runtime_error("This AI model isn't made for searching. Choose another in Knowledge settings.");
    batch.reset(llama_batch_ext_init(context.get()));
}

std::vector<float> Reader::meaning(const std::string & text) {
    take_in(tokens_of(text));
    const float * numbers = llama_get_embeddings_seq(context.get(), 0);
    if (!numbers) throw std::runtime_error("The search model on this phone couldn't read a text.");
    return std::vector<float>(numbers, numbers + llama_model_n_embd_out(model.get()));
}

// A text that is too long loses its end, but not the mark that ends it: some models put the meaning there.
std::vector<llama_token> Reader::tokens_of(const std::string & text) const {
    auto tokens = common_tokenize(context.get(), text, true, false);
    if (tokens.size() > MOST_TOKENS) {
        tokens[MOST_TOKENS - 1] = tokens.back();
        tokens.resize(MOST_TOKENS);
    }
    return tokens;
}

void Reader::take_in(const std::vector<llama_token> & tokens) {
    if (auto * memory = llama_get_memory(context.get())) llama_memory_clear(memory, true);
    llama_batch_ext_clear(batch.get());
    for (size_t i = 0; i < tokens.size(); i++) {
        const llama_pos place = i;
        const int at = llama_batch_ext_add_token(batch.get(), 0, tokens[i]);
        if (at < 0) throw std::runtime_error("The search model on this phone couldn't go on.");
        llama_batch_ext_set_pos(batch.get(), at, &place);
        llama_batch_ext_set_output_embd(batch.get(), at, true);
    }
    if (llama_process(context.get(), LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) throw std::runtime_error("The search model on this phone couldn't go on.");
}
