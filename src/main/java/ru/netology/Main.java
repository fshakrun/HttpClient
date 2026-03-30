package ru.netology;

import ru.netology.Server;

public class Main {
    public static void main(String[] args) {
        Server server = new Server();

        server.addHandler("GET", "/messages", (request, out) -> {
            String last = request.getQueryParam("last");

            String response = "last = " + last;

            out.write((
                    "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: text/plain\r\n" +
                            "Content-Length: " + response.length() + "\r\n" +
                            "\r\n" +
                            response
            ).getBytes());
            out.flush();
        });

        server.listen(9999);
    }
}