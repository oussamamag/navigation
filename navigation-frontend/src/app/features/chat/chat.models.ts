export type RoomType = 'DIRECT' | 'GROUP' | 'SERVICE';

export interface ChatRoom {
  id: string;
  name: string;
  type: RoomType;
  members: string[];
  memberCount: number;
}

export interface ChatMessage {
  id: string;
  roomId: string;
  sender: string;
  content: string;
  pinned: boolean;
  sentAt: string;
}

export interface CreateRoomPayload {
  name: string;
  type: RoomType;
  memberUsernames: string[];
}
