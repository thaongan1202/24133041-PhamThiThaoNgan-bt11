# Tài liệu tham khảo (References)

Chỉ liệt kê các nguồn tài liệu chính thức đã được tra cứu và sử dụng trong quá trình xây dựng dự án **SupportFlow**:

1. **IETF – RFC 6455: The WebSocket Protocol**  
   https://www.rfc-editor.org/rfc/rfc6455  
   *(Opening handshake, `Sec-WebSocket-Key`/`Accept`, frame format, masking, opcodes `0x1`, `0x8`, `0x9` Ping, `0xA` Pong).*

2. **Spring Framework Reference – STOMP over WebSocket**  
   https://docs.spring.io/spring-framework/reference/web/websocket/stomp.html  
   *(EnableWebSocketMessageBroker, simple broker, external broker, `@MessageMapping`, user destinations, authentication/authorization).*

3. **Spring Framework Reference – WebSocket Support**  
   https://docs.spring.io/spring-framework/reference/web/websocket.html

4. **Spring Boot Official Guide – Using WebSocket to build an interactive web application**  
   https://spring.io/guides/gs/messaging-stomp-websocket

5. **Spring Boot Reference Documentation**  
   https://docs.spring.io/spring-boot/reference/

6. **STOMP Protocol Specification – Version 1.2**  
   https://stomp.github.io/stomp-specification-1.2.html  
   *(Cấu trúc frame, lệnh `CONNECT`, `CONNECTED`, `SUBSCRIBE`, `SEND`, `MESSAGE`, `DISCONNECT`, cơ chế `heart-beat`).*

7. **MDN Web Docs – WebSocket API & Server-Sent Events**  
   https://developer.mozilla.org/en-US/docs/Web/API/WebSockets_API  
   https://developer.mozilla.org/en-US/docs/Web/API/Server-sent_events

8. **OWASP – WebSocket Security Cheat Sheet**  
   https://cheatsheetseries.owasp.org/cheatsheets/WebSocket_Security_Cheat_Sheet.html  
   *(Origin validation chống CSWSH, SameSite cookie, xác thực, phân quyền theo từng message/subscription, đóng kết nối khi hết phiên).*
