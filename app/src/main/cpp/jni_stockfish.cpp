#include <jni.h>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <deque>
#include <iostream>
#include <mutex>
#include <streambuf>
#include <string>
#include <thread>

#include "bitboard.h"
#include "position.h"
#include "tune.h"
#include "uci.h"

namespace {

class QueueInStreamBuf : public std::streambuf {
public:
    void reset() {
        std::lock_guard<std::mutex> lock(mu_);
        lines_.clear();
        current_.clear();
        pos_ = 0;
        closed_ = false;
        setg(nullptr, nullptr, nullptr);
    }

    void pushLine(const std::string& line) {
        {
            std::lock_guard<std::mutex> lock(mu_);
            if (closed_) return;
            lines_.push_back(line + "\n");
        }
        cv_.notify_one();
    }

    void close() {
        {
            std::lock_guard<std::mutex> lock(mu_);
            closed_ = true;
        }
        cv_.notify_all();
    }

protected:
    int_type underflow() override {
        if (gptr() < egptr()) {
            return traits_type::to_int_type(*gptr());
        }
        std::unique_lock<std::mutex> lock(mu_);
        cv_.wait(lock, [this] { return !lines_.empty() || closed_; });
        if (lines_.empty() && closed_) {
            return traits_type::eof();
        }
        current_ = std::move(lines_.front());
        lines_.pop_front();
        char* begin = &current_[0];
        setg(begin, begin, begin + current_.size());
        return traits_type::to_int_type(*gptr());
    }

private:
    std::mutex mu_;
    std::condition_variable cv_;
    std::deque<std::string> lines_;
    std::string current_;
    size_t pos_ = 0;
    bool closed_ = false;
};

class QueueOutStreamBuf : public std::streambuf {
public:
    void reset() {
        std::lock_guard<std::mutex> lock(mu_);
        lines_.clear();
        buffer_.clear();
        closed_ = false;
    }

    void close() {
        {
            std::lock_guard<std::mutex> lock(mu_);
            if (!buffer_.empty()) {
                lines_.push_back(std::move(buffer_));
                buffer_.clear();
            }
            closed_ = true;
        }
        cv_.notify_all();
    }

    // Returns: 1 = line ready, 0 = timeout, -1 = closed/EOF
    int popLine(std::string& outLine, int timeoutMs) {
        std::unique_lock<std::mutex> lock(mu_);
        if (lines_.empty() && !closed_) {
            cv_.wait_for(lock, std::chrono::milliseconds(timeoutMs), [this] {
                return !lines_.empty() || closed_;
            });
        }
        if (!lines_.empty()) {
            outLine = std::move(lines_.front());
            lines_.pop_front();
            return 1;
        }
        return closed_ ? -1 : 0;
    }

protected:
    int_type overflow(int_type ch) override {
        if (ch == traits_type::eof()) return traits_type::not_eof(ch);
        char c = traits_type::to_char_type(ch);
        appendChar(c);
        return ch;
    }

    std::streamsize xsputn(const char* s, std::streamsize count) override {
        std::lock_guard<std::mutex> lock(mu_);
        bool addedLine = false;
        for (std::streamsize i = 0; i < count; ++i) {
            char c = s[i];
            if (c == '\n') {
                if (!buffer_.empty() && buffer_.back() == '\r') {
                    buffer_.pop_back();
                }
                lines_.push_back(std::move(buffer_));
                buffer_.clear();
                addedLine = true;
            } else {
                buffer_.push_back(c);
            }
        }
        if (addedLine) cv_.notify_one();
        return count;
    }

    int sync() override {
        return 0;
    }

private:
    void appendChar(char c) {
        bool addedLine = false;
        {
            std::lock_guard<std::mutex> lock(mu_);
            if (c == '\n') {
                if (!buffer_.empty() && buffer_.back() == '\r') {
                    buffer_.pop_back();
                }
                lines_.push_back(std::move(buffer_));
                buffer_.clear();
                addedLine = true;
            } else {
                buffer_.push_back(c);
            }
        }
        if (addedLine) cv_.notify_one();
    }

    std::mutex mu_;
    std::condition_variable cv_;
    std::deque<std::string> lines_;
    std::string buffer_;
    bool closed_ = false;
};

std::mutex g_lifecycleMutex;
std::once_flag g_staticInitFlag;
QueueInStreamBuf g_inBuf;
QueueOutStreamBuf g_outBuf;
std::streambuf* g_origCin = nullptr;
std::streambuf* g_origCout = nullptr;
std::thread g_engineThread;
std::atomic<bool> g_running{false};

void stopEngineLocked() {
    if (g_running.load()) {
        g_inBuf.pushLine("quit");
        g_inBuf.close();
    } else {
        g_inBuf.close();
    }
    if (g_engineThread.joinable()) {
        g_engineThread.join();
    }
    g_outBuf.close();
    if (g_origCin) {
        std::cin.rdbuf(g_origCin);
        g_origCin = nullptr;
    }
    if (g_origCout) {
        std::cout.rdbuf(g_origCout);
        g_origCout = nullptr;
    }
    g_running.store(false);
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_chessvision_ai_engine_uci_StockfishNativeBridge_nativeStart(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_lifecycleMutex);
    if (g_running.load()) {
        return JNI_TRUE;
    }
    stopEngineLocked();

    g_inBuf.reset();
    g_outBuf.reset();

    g_origCin = std::cin.rdbuf(&g_inBuf);
    g_origCout = std::cout.rdbuf(&g_outBuf);
    std::cin.clear();
    std::cout.clear();

    g_running.store(true);
    g_engineThread = std::thread([]() {
        std::call_once(g_staticInitFlag, []() {
            Stockfish::Bitboards::init();
            Stockfish::Position::init();
        });

        char arg0[] = "stockfish";
        char* argv[] = {arg0, nullptr};
        Stockfish::UCIEngine uci(1, argv);
        Stockfish::Tune::init(uci.engine_options());
        uci.loop();

        g_running.store(false);
        g_outBuf.close();
    });

    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_chessvision_ai_engine_uci_StockfishNativeBridge_nativeSendCommand(
    JNIEnv* env,
    jobject,
    jstring command
) {
    if (!command) return;
    const char* utf = env->GetStringUTFChars(command, nullptr);
    if (utf) {
        std::string cmd(utf);
        env->ReleaseStringUTFChars(command, utf);
        g_inBuf.pushLine(cmd);
    }
}

JNIEXPORT jstring JNICALL
Java_com_chessvision_ai_engine_uci_StockfishNativeBridge_nativeReadLine(
    JNIEnv* env,
    jobject,
    jint timeoutMs
) {
    std::string line;
    int status = g_outBuf.popLine(line, timeoutMs > 0 ? timeoutMs : 500);
    if (status == 1) {
        return env->NewStringUTF(line.c_str());
    }
    if (status == 0) {
        // Timeout tick: return empty string so Kotlin can check deadline
        return env->NewStringUTF("");
    }
    return nullptr;  // EOF / closed
}

JNIEXPORT void JNICALL
Java_com_chessvision_ai_engine_uci_StockfishNativeBridge_nativeStop(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_lifecycleMutex);
    stopEngineLocked();
}

JNIEXPORT jboolean JNICALL
Java_com_chessvision_ai_engine_uci_StockfishNativeBridge_nativeIsAlive(JNIEnv*, jobject) {
    return g_running.load() ? JNI_TRUE : JNI_FALSE;
}

}  // extern "C"
