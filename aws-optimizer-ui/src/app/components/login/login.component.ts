import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.scss']
})
export class LoginComponent implements OnInit {
  isLoading = false;
  isMockMode = environment.useMockAuth;

  constructor(
    public authService: AuthService,
    private router: Router
  ) {}

  ngOnInit(): void {
    // If already authenticated, redirect to account selection
    if (this.authService.isAuthenticated()) {
      this.router.navigate(['/account-selection']);
    }
  }

  async loginWithSSO(): Promise<void> {
    this.isLoading = true;
    await this.authService.loginWithSSO();
    this.isLoading = false;
  }
}
