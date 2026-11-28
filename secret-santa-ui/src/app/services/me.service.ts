import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  DelegateOption,
  DelegationRequest,
  MyDelegation,
  ReceiverInfo,
  Wishlist,
  WishlistItem,
  WishlistItemRequest,
} from '../core/models';

@Injectable({ providedIn: 'root' })
export class MeService {
  private readonly http = inject(HttpClient);

  receiver(): Observable<ReceiverInfo> {
    return this.http.get<ReceiverInfo>('/api/me/receiver');
  }

  wishlist(): Observable<Wishlist> {
    return this.http.get<Wishlist>('/api/me/wishlist');
  }

  addItem(item: WishlistItemRequest): Observable<WishlistItem> {
    return this.http.post<WishlistItem>('/api/me/wishlist', item);
  }

  updateItem(id: number, item: WishlistItemRequest): Observable<WishlistItem> {
    return this.http.put<WishlistItem>(`/api/me/wishlist/${id}`, item);
  }

  deleteItem(id: number): Observable<void> {
    return this.http.delete<void>(`/api/me/wishlist/${id}`);
  }

  delegation(): Observable<MyDelegation> {
    return this.http.get<MyDelegation>('/api/me/delegation');
  }

  delegationCandidates(): Observable<DelegateOption[]> {
    return this.http.get<DelegateOption[]>('/api/me/delegation/candidates');
  }

  saveDelegation(request: DelegationRequest): Observable<MyDelegation> {
    return this.http.put<MyDelegation>('/api/me/delegation', request);
  }

  removeDelegation(): Observable<void> {
    return this.http.delete<void>('/api/me/delegation');
  }
}
