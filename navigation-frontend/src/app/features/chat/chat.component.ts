import { DatePipe } from '@angular/common';
import {
  AfterViewChecked,
  Component,
  ElementRef,
  OnDestroy,
  OnInit,
  ViewChild,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Subscription } from 'rxjs';
import { AuthService } from '../../core/services/auth.service';
import { CreateRoomDialogComponent } from './create-room-dialog.component';
import { ChatMessage, ChatRoom } from './chat.models';
import { ChatService } from './chat.service';

@Component({
  selector: 'app-chat',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatTooltipModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './chat.component.html',
  styleUrl: './chat.component.scss',
})
export class ChatComponent implements OnInit, OnDestroy, AfterViewChecked {
  private readonly chat = inject(ChatService);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);

  readonly rooms = signal<ChatRoom[]>([]);
  readonly activeRoom = signal<ChatRoom | null>(null);
  readonly messages = signal<ChatMessage[]>([]);
  readonly unread = signal<Set<string>>(new Set());
  readonly me = this.auth.user()?.username ?? '';

  draft = '';
  search = '';
  private sub?: Subscription;
  private shouldScroll = false;

  @ViewChild('thread') thread?: ElementRef<HTMLDivElement>;

  ngOnInit(): void {
    this.chat.connect();
    this.sub = this.chat.messages$.subscribe((msg) => this.onIncoming(msg));
    this.loadRooms();
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
    this.chat.disconnect();
  }

  ngAfterViewChecked(): void {
    if (this.shouldScroll && this.thread) {
      this.thread.nativeElement.scrollTop = this.thread.nativeElement.scrollHeight;
      this.shouldScroll = false;
    }
  }

  loadRooms(): void {
    this.chat.listRooms().subscribe((r) => {
      this.rooms.set(r);
      if (!this.activeRoom() && r.length) {
        this.select(r[0]);
      }
    });
  }

  select(room: ChatRoom): void {
    this.activeRoom.set(room);
    this.search = '';
    this.unread.update((s) => {
      const next = new Set(s);
      next.delete(room.id);
      return next;
    });
    this.loadHistory();
  }

  loadHistory(): void {
    const room = this.activeRoom();
    if (!room) return;
    this.chat.history(room.id, this.search.trim()).subscribe((m) => {
      this.messages.set(m);
      this.shouldScroll = true;
    });
  }

  send(): void {
    const room = this.activeRoom();
    const content = this.draft.trim();
    if (!room || !content) return;
    this.draft = '';
    this.chat.send(room.id, content).subscribe({
      error: () => this.snack.open('Envoi impossible', 'Fermer', { duration: 4000 }),
    });
    // The message returns via the WebSocket queue and is appended in onIncoming().
  }

  togglePin(msg: ChatMessage): void {
    this.chat.togglePin(msg.id).subscribe((updated) => {
      this.messages.update((list) => list.map((m) => (m.id === updated.id ? updated : m)));
    });
  }

  createRoom(): void {
    this.dialog.open(CreateRoomDialogComponent).afterClosed().subscribe((payload) => {
      if (payload) {
        this.chat.createRoom(payload).subscribe({
          next: (room) => {
            this.snack.open('Salon créé', 'OK', { duration: 2000 });
            this.rooms.update((r) => [...r, room]);
            this.select(room);
          },
          error: (e) => this.snack.open(e?.error?.detail ?? 'Création impossible', 'Fermer', { duration: 5000 }),
        });
      }
    });
  }

  isMine(msg: ChatMessage): boolean {
    return msg.sender === this.me;
  }

  hasUnread(roomId: string): boolean {
    return this.unread().has(roomId);
  }

  private onIncoming(msg: ChatMessage): void {
    if (this.activeRoom()?.id === msg.roomId) {
      this.messages.update((list) => (list.some((m) => m.id === msg.id) ? list : [...list, msg]));
      this.shouldScroll = true;
    } else {
      this.unread.update((s) => new Set(s).add(msg.roomId));
    }
  }
}
