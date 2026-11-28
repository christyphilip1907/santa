import { inject } from '@angular/core';
import { Routes } from '@angular/router';
import { AuthService } from './core/auth.service';
import { adminOnlyGuard, guestOnlyGuard, loggedInGuard } from './core/guards';

export const routes: Routes = [
  {
    path: 'login',
    title: 'Log in · Secret Santa',
    canActivate: [guestOnlyGuard],
    loadComponent: () => import('./pages/login/login').then((m) => m.LoginPage),
  },
  {
    path: '',
    canActivate: [loggedInGuard],
    loadComponent: () => import('./core/layout/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        redirectTo: () => (inject(AuthService).isAdmin() ? 'admin/draw' : 'my-giftee'),
      },
      {
        path: 'admin/draw',
        title: 'Draw · Secret Santa',
        canActivate: [adminOnlyGuard],
        loadComponent: () => import('./pages/admin-draw/admin-draw').then((m) => m.AdminDrawPage),
      },
      {
        path: 'admin/status',
        title: 'Status · Secret Santa',
        canActivate: [adminOnlyGuard],
        loadComponent: () => import('./pages/admin-status/admin-status').then((m) => m.AdminStatusPage),
      },
      {
        path: 'admin/delegations',
        title: 'Delegations · Secret Santa',
        canActivate: [adminOnlyGuard],
        loadComponent: () =>
          import('./pages/admin-delegations/admin-delegations').then((m) => m.AdminDelegationsPage),
      },
      {
        path: 'my-giftee',
        title: 'My Giftee · Secret Santa',
        loadComponent: () => import('./pages/my-giftee/my-giftee').then((m) => m.MyGifteePage),
      },
      {
        path: 'my-wishlist',
        title: 'My wishlist · Secret Santa',
        loadComponent: () => import('./pages/my-wishlist/my-wishlist').then((m) => m.MyWishlistPage),
      },
      {
        path: 'my-delegation',
        title: 'Delegation · Secret Santa',
        loadComponent: () => import('./pages/my-delegation/my-delegation').then((m) => m.MyDelegationPage),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
