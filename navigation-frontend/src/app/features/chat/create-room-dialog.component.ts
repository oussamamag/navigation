import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { AuthService } from '../../core/services/auth.service';
import { CreateRoomPayload, RoomType } from './chat.models';
import { ChatService } from './chat.service';

@Component({
  selector: 'app-create-room-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
  ],
  template: `
    <h2 mat-dialog-title>Nouveau salon</h2>
    <mat-dialog-content>
      <form [formGroup]="form" class="room-form">
        <mat-form-field appearance="outline">
          <mat-label>Nom</mat-label>
          <input matInput formControlName="name" />
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Type</mat-label>
          <mat-select formControlName="type">
            <mat-option value="GROUP">Groupe</mat-option>
            <mat-option value="SERVICE">Service</mat-option>
            <mat-option value="DIRECT">Direct</mat-option>
          </mat-select>
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Membres</mat-label>
          <mat-select formControlName="members" multiple>
            @for (u of others(); track u) {
              <mat-option [value]="u">{{ u }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" (click)="save()">Créer</button>
    </mat-dialog-actions>
  `,
  styles: [
    `.room-form { display: flex; flex-direction: column; gap: 4px; width: 100%; min-width: min(380px, 68vw); padding-top: 8px; }
     mat-form-field { width: 100%; }`,
  ],
})
export class CreateRoomDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly chat = inject(ChatService);
  private readonly auth = inject(AuthService);
  private readonly ref = inject(MatDialogRef<CreateRoomDialogComponent>);

  readonly others = signal<string[]>([]);

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required]],
    type: ['GROUP' as RoomType, [Validators.required]],
    members: [[] as string[]],
  });

  ngOnInit(): void {
    const me = this.auth.user()?.username;
    this.chat.directory().subscribe((users) => this.others.set(users.filter((u) => u !== me)));
  }

  save(): void {
    if (this.form.invalid) return;
    const v = this.form.getRawValue();
    const payload: CreateRoomPayload = { name: v.name, type: v.type, memberUsernames: v.members };
    this.ref.close(payload);
  }
}
