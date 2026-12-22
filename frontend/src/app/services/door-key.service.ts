import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

/** Key of one phone that can only open the front door. */
export interface DoorKeyInfo {
  id: number;
  name: string;
  createdAt: string;
  lastUsedAt: string | null;
}

/** The key text is part of this answer only, the server keeps just its hash. */
export interface CreatedDoorKey {
  info: DoorKeyInfo;
  key: string;
}

@Injectable({ providedIn: 'root' })
export class DoorKeyService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/admin/door-keys';

  getKeys(): Observable<DoorKeyInfo[]> {
    return this.http.get<DoorKeyInfo[]>(this.baseUrl);
  }

  createKey(name: string): Observable<CreatedDoorKey> {
    return this.http.post<CreatedDoorKey>(this.baseUrl, { name });
  }

  deleteKey(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }
}
