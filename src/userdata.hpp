#pragma once

#include <cerrno>
#include <cstdio>
#include <cstdlib>
#include <string>
#include <string_view>

#ifdef __linux__
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/time.h>
#include <sys/un.h>
#include <unistd.h>
#endif

// Request a write window only for the extension's own persistent files.
inline bool usesOneKVMUserdata(std::string_view path) {
#ifdef __linux__
  const char *extension = std::getenv("ONEKVM_EXTENSION_ID");
  const char *directory = std::getenv("ONEKVM_EXTENSION_DATA");
  if (extension == nullptr || std::string_view(extension) != "zerotier" ||
      directory == nullptr || *directory != '/')
    return false;
  const std::string_view root(directory);
  return path.size() > root.size() && path.substr(0, root.size()) == root &&
         path[root.size()] == '/';
#else
  (void)path;
  return false;
#endif
}

#ifdef __linux__
namespace onekvm_userdata {
inline bool acknowledged(int fd) {
  constexpr std::string_view reply = "ok\n";
  for (char expected : reply) {
    char byte;
    ssize_t count;
    do {
      count = recv(fd, &byte, 1, 0);
    } while (count < 0 && errno == EINTR);
    if (count != 1 || byte != expected)
      return false;
  }
  return true;
}
} // namespace onekvm_userdata
#endif

template <typename Save>
bool withOneKVMUserdataWrite(std::string_view path, Save save) {
#ifdef __linux__
  if (usesOneKVMUserdata(path)) {
    const sockaddr_un address{AF_UNIX, "/run/onekvm/extension-userdata-write.sock"};
    const int fd = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (fd < 0)
      return false;

    const timeval timeout{15, 0};
    bool success = false;
    if (setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &timeout, sizeof(timeout)) == 0 &&
        setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof(timeout)) == 0 &&
        connect(fd, reinterpret_cast<const sockaddr *>(&address), sizeof(address)) == 0 &&
        send(fd, "W", 1, MSG_NOSIGNAL) == 1 && onekvm_userdata::acknowledged(fd)) {
      const bool saved = save();
      success = shutdown(fd, SHUT_WR) == 0 && onekvm_userdata::acknowledged(fd) && saved;
    }
    close(fd);
    return success;
  }
#else
  (void)path;
#endif
  return save();
}

#ifdef __linux__
inline bool writeOneKVMUserdataFile(const char *path, const void *data,
                                  std::size_t size, const char *directory = "") {
  return withOneKVMUserdataWrite(path, [&] {
    if (*directory && mkdir(directory, 0700) != 0 && errno != EEXIST)
      return false;
    std::string temporary = std::string(path) + ".XXXXXX";
    const int fd = mkstemp(temporary.data());
    if (fd < 0)
      return false;
    const char *next = static_cast<const char *>(data);
    while (size > 0) {
      const ssize_t count = write(fd, next, size);
      if (count < 0 && errno == EINTR)
        continue;
      if (count <= 0)
        break;
      next += count;
      size -= static_cast<std::size_t>(count);
    }
    const bool complete = size == 0 && fsync(fd) == 0;
    if (close(fd) == 0 && complete && rename(temporary.c_str(), path) == 0)
      return true;
    unlink(temporary.c_str());
    return false;
  });
}
#endif

