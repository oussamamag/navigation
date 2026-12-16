import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Client } from '@stomp/stompjs';
import { Observable, Subject } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../../core/services/auth.service';
import { ChatMessage, ChatRoom, CreateRoomPayload } from './chat.models';

/** REST + STOMP-over-WebSocket client for the internal chat. */
@Injectable({ providedIn: 'root' })
export class ChatService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly base = `${environment.apiUrl}/api/v1/chat`;

  private client?: Client;
  private readonly incoming = new Subject<ChatMessage>();
  /** Real-time messages pushed to the current user across all their rooms. */
  readonly messages$ = this.incoming.asObservable();

  // --- REST ---------------------------------------------------------------

  listRooms(): Observable<ChatRoom[]> {
    return this.http.get<ChatRoom[]>(`${this.base}/rooms`);
  }

  createRoom(payload: CreateRoomPayload): Observable<ChatRoom> {
    return this.http.post<ChatRoom>(`${this.base}/rooms`, payload);
  }

  history(roomId: string, q: string): Observable<ChatMessage[]> {
    const params = q ? { params: { q } } : {};
    return this.http.get<ChatMessage[]>(`${this.base}/rooms/${roomId}/messages`, params);
  }

  send(roomId: string, content: string): Observable<ChatMessage> {
    return this.http.post<ChatMessage>(`${this.base}/rooms/${roomId}/messages`, { content });
  }

  togglePin(messageId: string): Observable<ChatMessage> {
    return this.http.put<ChatMessage>(`${this.base}/messages/${messageId}/pin`, {});
  }

  directory(): Observable<string[]> {
    return this.http.get<string[]>(`${this.base}/users`);
  }

  // --- WebSocket ----------------------------------------------------------

  connect(): void {
    if (this.client?.active) {
      return;
    }
    const token = this.auth.token;
    const proto = window.location.protocol === 'https:' ? 'wss' : 'ws';
    this.client = new Client({
      brokerURL: `${proto}://${window.location.host}/ws`,
      connectHeaders: token ? { Authorization: `Bearer ${token}` } : {},
      reconnectDelay: 4000,
      onConnect: () => {
        this.client?.subscribe('/user/queue/messages', (frame) => {
          this.incoming.next(JSON.parse(frame.body) as ChatMessage);
        });
      },
    });
    this.client.activate();
  }

  disconnect(): void {
    this.client?.deactivate();
    this.client = undefined;
  }
}
