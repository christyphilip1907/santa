export type Role = 'ADMIN' | 'EMPLOYEE';
export type WorkGroup = 'OFFICE' | 'REMOTE';
export type EventStatus = 'DRAFT' | 'CONFIRMED';
export type MsgStatus = 'PENDING' | 'SENT' | 'FAILED';

export interface User {
  id: number;
  empCode: string;
  name: string;
  role: Role;
}

export interface LoginResponse {
  token: string;
  expiresAt: string;
  user: User;
}

export interface Session {
  token: string;
  expiresAt: string;
  user: User;
}

export interface ApiError {
  message: string;
}

export interface RowError {
  row: number;
  empCode: string | null;
  message: string;
}

export interface UploadSummary {
  totalRows: number;
  created: number;
  updated: number;
  deactivated: number;
  draftDrawCleared: boolean;
  errors: RowError[];
}

export interface Assignment {
  id: number;
  group: WorkGroup;
  giverId: number;
  giverCode: string;
  giverName: string;
  giverEmail: string;
  receiverId: number;
  receiverCode: string;
  receiverName: string;
  msgStatus: MsgStatus;
  msgSentAt: string | null;
  error: string | null;
}

export interface SantaEvent {
  id: number;
  name: string;
  status: EventStatus;
  createdAt: string;
  assignments: Assignment[];
  counts: Record<MsgStatus, number>;
}

export interface EventSummary {
  id: number;
  name: string;
  status: EventStatus;
  createdAt: string;
  participants: number;
}

export interface WishlistItem {
  id: number;
  preference1: string | null;
  preference2: string | null;
  preference3: string | null;
  categories: string[];
  otherCategory: string | null;
}

export interface WishlistItemRequest {
  preference1: string | null;
  preference2: string | null;
  preference3: string | null;
  categories: string[];
  otherCategory: string | null;
}

export interface Wishlist {
  open: boolean;
  eventId: number | null;
  eventName: string | null;
  eventStatus: EventStatus | null;
  categoryOptions: string[];
  items: WishlistItem[];
}

export interface WishlistUploadSummary {
  eventId: number;
  eventName: string;
  totalRows: number;
  imported: number;
  employees: number;
  errors: RowError[];
}

export interface Person {
  empCode: string;
  name: string;
  email: string;
  group: WorkGroup;
}

export interface ReceiverInfo {
  assigned: boolean;
  message: string | null;
  eventId: number | null;
  eventName: string | null;
  receiver: Person | null;
  wishlist: WishlistItem[];
}

export interface MailStatus {
  enabled: boolean;
  host: string | null;
  port: number | null;
  username: string | null;
  from: string;
}

export interface DelegateOption {
  id: number;
  empCode: string;
  name: string;
}

export interface MyDelegation {
  open: boolean;
  canDelegate: boolean;
  message: string | null;
  eventId: number | null;
  eventName: string | null;
  delegate: DelegateOption | null;
  note: string | null;
  updatedAt: string | null;
}

export interface DelegationRequest {
  delegateId: number;
  note: string | null;
}

export interface AdminDelegation {
  id: number;
  employeeCode: string;
  employeeName: string;
  employeeEmail: string;
  delegateCode: string;
  delegateName: string;
  delegateEmail: string;
  /** The employee's Secret Santa (who brings the gift); null before the draw. */
  giverName: string | null;
  note: string | null;
  updatedAt: string;
}

export interface AdminDelegations {
  eventId: number;
  eventName: string;
  delegations: AdminDelegation[];
}
