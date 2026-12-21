import { describe, it, beforeAll, afterAll, beforeEach, expect } from 'vitest';
import {
  initializeTestEnvironment,
  RulesTestEnvironment,
  assertSucceeds,
  assertFails,
} from '@firebase/rules-unit-testing';
import * as fs from 'fs';
import * as path from 'path';

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  const rules = fs.readFileSync(path.resolve(__dirname, 'firestore.rules'), 'utf8');
  testEnv = await initializeTestEnvironment({
    projectId: 'demo-no-project',
    firestore: {
      host: '127.0.0.1',
      port: 8085,
      rules: rules,
    },
  });
});

afterAll(async () => {
  await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

describe('Firestore Security Rules Comprehensive Tests', () => {

  describe('Unauthenticated Access', () => {
    it('denies unauthenticated read/write to users', async () => {
      const db = testEnv.unauthenticatedContext().firestore();
      await assertFails(db.collection('users').doc('userA').get());
      await assertFails(db.collection('users').doc('userA').set({ id: 'userA' }));
    });

    it('denies unauthenticated read to chat rooms and messages', async () => {
      const db = testEnv.unauthenticatedContext().firestore();
      await assertFails(db.collection('chat_rooms').doc('userA_userB').get());
    });

    it('denies unauthenticated read to groups', async () => {
      const db = testEnv.unauthenticatedContext().firestore();
      await assertFails(db.collection('groups').doc('group1').get());
    });

    it('denies unauthenticated read to calls', async () => {
      const db = testEnv.unauthenticatedContext().firestore();
      await assertFails(db.collection('calls').doc('call1').get());
    });
  });

  describe('Users Collection', () => {
    it('allows authenticated user to read any user profile', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(db.collection('users').doc('userB').get());
    });

    it('allows user to create/update their own profile', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        db.collection('users').doc('userA').set({
          id: 'userA',
          email: 'solomon@gmail.com',
          phoneNumber: '0911223344',
          displayName: 'Solomon',
          username: '@solomon',
          bio: 'Hi',
          avatarUrl: null,
          isOnline: true,
          lastSeen: Date.now(),
          createdAt: Date.now(),
          fcmToken: null
        })
      );
    });

    it('denies user from updating another user profile', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        db.collection('users').doc('userB').set({
          id: 'userB',
          displayName: 'Hacker'
        })
      );
    });
  });

  describe('Users Collection - Advanced Protection', () => {
    it('denies user from changing protected fields like email, phoneNumber, id, or adding role', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('users').doc('userA').set({
          id: 'userA',
          email: 'orig@gmail.com',
          phoneNumber: '0911223344',
          displayName: 'Solomon',
          createdAt: Date.now()
        });
      });

      const db = testEnv.authenticatedContext('userA').firestore();
      await assertFails(db.collection('users').doc('userA').update({ email: 'hacker@gmail.com' }));
      await assertFails(db.collection('users').doc('userA').update({ role: 'admin' }));
    });

    it('allows user to update allowed profile fields (displayName, username, bio, avatarUrl)', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('users').doc('userA').set({
          id: 'userA',
          email: 'solomon@gmail.com',
          phoneNumber: '0911223344',
          displayName: 'Solomon',
          username: '@solomon',
          bio: 'Hi',
          avatarUrl: null,
          isOnline: true,
          lastSeen: Date.now(),
          createdAt: Date.now(),
          fcmToken: null
        });
      });

      const db = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        db.collection('users').doc('userA').update({
          displayName: 'New Name',
          username: '@newname',
          bio: 'Hello world',
          avatarUrl: 'https://example.com/avatar.jpg'
        })
      );
    });
  });

  describe('Messages Subcollection', () => {
    const room = 'userA_userB';

    it('allows participant to create a valid message', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        db.collection('chat_rooms').doc(room).collection('messages').doc('msg1').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null
        })
      );
    });

    it('denies non-participant from creating a message', async () => {
      const db = testEnv.authenticatedContext('userC').firestore();
      await assertFails(
        db.collection('chat_rooms').doc(room).collection('messages').doc('msg1').set({
          senderId: 'userC',
          senderName: 'User C',
          senderAvatarUrl: null,
          text: 'Hacker message',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null
        })
      );
    });

    it('denies access to a direct conversation when either participant has blocked the other', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('blocks').doc('userA').collection('users').doc('userB')
          .set({ blockedAt: Date.now() });
      });

      const blockedUserDb = testEnv.authenticatedContext('userB').firestore();
      await assertFails(
        blockedUserDb.collection('chat_rooms').doc(room).collection('messages').get()
      );
      await assertFails(
        blockedUserDb.collection('chat_rooms').doc(room).collection('messages').doc('blocked').set({
          senderId: 'userB',
          text: 'This should be denied',
          messageType: 'TEXT',
          timestamp: Date.now()
        })
      );
    });

    it('allows sender to edit their own message text', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msg1').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Original',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msg1').update({
          text: 'Edited text',
          isEdited: true
        })
      );
    });

    it('allows sender to soft delete their own message', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msg2').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Original',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msg2').update({
          text: 'ይህ መልእክት ተሰርዟል',
          isDeleted: true
        })
      );
    });

    it('denies editing a deleted message', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msg3').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'ይህ መልእክት ተሰርዟል',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: true,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msg3').update({
          text: 'Trying to edit deleted message',
          isEdited: true
        })
      );
    });

    it('denies senderId tampering during update', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msg4').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Original',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msg4').update({
          senderId: 'userB',
          text: 'Tampered sender'
        })
      );
    });

    it('allows recipient to update isRead to true', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msg1').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Original',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null
        });
      });

      const userBDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(
        userBDb.collection('chat_rooms').doc(room).collection('messages').doc('msg1').update({
          isRead: true
        })
      );
    });
  });

  describe('Typing Subcollection', () => {
    const room = 'userA_userB';

    it('allows user to update their own typing status with Boolean', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        db.collection('chat_rooms').doc(room).collection('typing').doc('userA').set({
          isTyping: true
        })
      );
    });

    it('denies user from updating typing status with non-Boolean values', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        db.collection('chat_rooms').doc(room).collection('typing').doc('userA').set({
          isTyping: 'yes'
        })
      );
    });

    it('denies user from updating another user typing status', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        db.collection('chat_rooms').doc(room).collection('typing').doc('userB').set({
          isTyping: true
        })
      );
    });
  });

  describe('Groups Collection', () => {
    it('allows member to read group document', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('groups').doc('group1').set({
          id: 'group1',
          name: 'Family',
          description: 'Family group',
          adminId: 'userA',
          memberIds: ['userA', 'userB'],
          createdAt: Date.now()
        });
      });

      const memberDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(memberDb.collection('groups').doc('group1').get());
    });

    it('denies non-member from reading group document', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('groups').doc('group1').set({
          id: 'group1',
          name: 'Family',
          description: 'Family group',
          adminId: 'userA',
          memberIds: ['userA', 'userB'],
          createdAt: Date.now()
        });
      });

      const outsiderDb = testEnv.authenticatedContext('userC').firestore();
      await assertFails(outsiderDb.collection('groups').doc('group1').get());
    });

    it('allows admin to update group name and description', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('groups').doc('group1').set({
          id: 'group1',
          name: 'Family',
          description: 'Family group',
          adminId: 'userA',
          memberIds: ['userA', 'userB'],
          createdAt: Date.now()
        });
      });

      const adminDb = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        adminDb.collection('groups').doc('group1').update({
          name: 'Updated Family',
          description: 'Updated description'
        })
      );
    });

    it('denies non-admin from updating group metadata', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('groups').doc('group1').set({
          id: 'group1',
          name: 'Family',
          description: 'Family group',
          adminId: 'userA',
          memberIds: ['userA', 'userB'],
          createdAt: Date.now()
        });
      });

      const memberDb = testEnv.authenticatedContext('userB').firestore();
      await assertFails(
        memberDb.collection('groups').doc('group1').update({
          name: 'Hacked Family'
        })
      );
    });

    it('protects the group owner while allowing admins to remove other members', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('groups').doc('group1').set({
          id: 'group1',
          name: 'Family',
          description: 'Family group',
          adminId: 'userA',
          memberIds: ['userA', 'userB'],
          createdAt: Date.now()
        });
      });

      const adminDb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(adminDb.collection('groups').doc('group1').update({ adminId: 'userB' }));
      await assertFails(adminDb.collection('groups').doc('group1').update({ memberIds: ['userB'] }));
      await assertFails(adminDb.collection('groups').doc('group1').update({ createdAt: 123456789 }));
      await assertSucceeds(adminDb.collection('groups').doc('group1').update({ memberIds: ['userA'] }));
    });

    it('allows a user to join only through an enabled invite code', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('groups').doc('group1').set({
          id: 'group1',
          name: 'Family',
          description: 'Family group',
          adminId: 'userA',
          memberIds: ['userA'],
          memberRoles: {},
          permissions: { sendMessages: true, sendMedia: true, inviteUsers: true, pinMessages: false, manageMembers: false },
          inviteCode: 'invite123',
          inviteLinkVisibility: 'public',
          createdAt: Date.now()
        });
      });

      const joiningDb = testEnv.authenticatedContext('userB').firestore();
      const group = joiningDb.collection('groups').doc('group1');
      await assertSucceeds(
        joiningDb.collection('groups')
          .where('inviteCode', '==', 'invite123')
          .where('inviteLinkVisibility', '==', 'public')
          .get()
      );
      await assertSucceeds(group.update({
        memberIds: ['userA', 'userB'],
        memberRoles: { userB: 'member' }
      }));
      await assertFails(group.update({
        memberIds: ['userA', 'userB', 'userC'],
        memberRoles: { userB: 'member', userC: 'member' }
      }));
    });

    it('enforces moderator invite and member-management permissions', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('groups').doc('group1').set({
          id: 'group1',
          name: 'Team',
          description: '',
          adminId: 'userA',
          memberIds: ['userA', 'userB'],
          memberRoles: { userB: 'moderator' },
          permissions: {
            sendMessages: true,
            sendMedia: true,
            inviteUsers: true,
            pinMessages: false,
            manageMembers: true
          },
          createdAt: Date.now()
        });
      });

      const moderatorGroup = testEnv.authenticatedContext('userB').firestore()
        .collection('groups').doc('group1');
      await assertSucceeds(moderatorGroup.update({ memberIds: ['userA', 'userB', 'userC'] }));
      await assertFails(moderatorGroup.update({ memberIds: ['userB', 'userC'] }));
      await assertSucceeds(moderatorGroup.update({ memberIds: ['userA', 'userB'] }));
    });
  });

  describe('Privacy and device sessions', () => {
    it('restricts privacy settings to their owner and validates setting values', async () => {
      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      const otherDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(ownerDb.collection('privacy').doc('userA').set({
        showOnlineStatus: false,
        showLastSeen: false,
        showNotificationPreview: false,
        updatedAt: Date.now()
      }));
      await assertFails(otherDb.collection('privacy').doc('userA').get());
      await assertFails(ownerDb.collection('privacy').doc('userA').update({ showOnlineStatus: 'no' }));
    });

    it('allows users to manage only their own well-formed device sessions', async () => {
      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      const otherDb = testEnv.authenticatedContext('userB').firestore();
      const session = ownerDb.collection('devices').doc('userA').collection('sessions').doc('device1');
      await assertSucceeds(session.set({
        userId: 'userA',
        deviceName: 'Android phone',
        platform: 'ANDROID',
        lastActiveAt: Date.now()
      }));
      await assertFails(otherDb.collection('devices').doc('userA').collection('sessions').doc('device1').delete());
      await assertFails(session.update({ platform: 'UNKNOWN' }));
    });

    it('allows users to write only their own notification tokens', async () => {
      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      const otherDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(ownerDb.collection('notification_tokens').doc('userA').collection('tokens').doc('token1').set({
        token: 'token1',
        platform: 'ANDROID',
        updatedAt: Date.now()
      }));
      await assertFails(otherDb.collection('notification_tokens').doc('userA').collection('tokens').doc('token2').set({
        token: 'token2',
        platform: 'ANDROID',
        updatedAt: Date.now()
      }));
    });
  });

  describe('Calls Collection', () => {
    it('allows caller to create a call with CALLING status', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        db.collection('calls').doc('call1').set({
          callId: 'call1',
          chatRoomId: 'userA_userB',
          callerId: 'userA',
          callerName: 'User A',
          receiverId: 'userB',
          receiverName: 'User B',
          callType: 'VIDEO',
          status: 'CALLING',
          timestamp: Date.now()
        })
      );
    });

    it('allows receiver to update call status to ACCEPTED using receiverDb', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('calls').doc('call1').set({
          callId: 'call1',
          chatRoomId: 'userA_userB',
          callerId: 'userA',
          callerName: 'User A',
          receiverId: 'userB',
          receiverName: 'User B',
          callType: 'VIDEO',
          status: 'CALLING',
          timestamp: Date.now()
        });
      });

      const receiverDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(
        receiverDb.collection('calls').doc('call1').update({ status: 'ACCEPTED' })
      );
    });

    it('allows receiver to update call status to REJECTED', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('calls').doc('call1').set({
          callId: 'call1',
          chatRoomId: 'userA_userB',
          callerId: 'userA',
          callerName: 'User A',
          receiverId: 'userB',
          receiverName: 'User B',
          callType: 'VIDEO',
          status: 'CALLING',
          timestamp: Date.now()
        });
      });

      const receiverDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(
        receiverDb.collection('calls').doc('call1').update({ status: 'REJECTED' })
      );
    });

    it('allows receiver to mark a calling session as MISSED without changing call details', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('calls').doc('expiredCall').set({
          callId: 'expiredCall',
          chatRoomId: 'userA_userB',
          callerId: 'userA',
          callerName: 'User A',
          receiverId: 'userB',
          receiverName: 'User B',
          callType: 'VIDEO',
          status: 'CALLING',
          timestamp: Date.now() - 60000
        });
      });

      const receiverDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(
        receiverDb.collection('calls').doc('expiredCall').update({ status: 'MISSED' })
      );
      await assertFails(
        receiverDb.collection('calls').doc('expiredCall').update({
          status: 'MISSED',
          callerName: 'Tampered'
        })
      );
    });

    it('allows caller or receiver to update call status to ENDED', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('calls').doc('call1').set({
          callId: 'call1',
          chatRoomId: 'userA_userB',
          callerId: 'userA',
          callerName: 'User A',
          receiverId: 'userB',
          receiverName: 'User B',
          callType: 'VIDEO',
          status: 'ACCEPTED',
          timestamp: Date.now()
        });
      });

      const callerDb = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        callerDb.collection('calls').doc('call1').update({ status: 'ENDED' })
      );
    });

    it('denies caller from changing call directly from CALLING to ACCEPTED or REJECTED, but allows ENDED', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('calls').doc('call1').set({
          callId: 'call1',
          chatRoomId: 'userA_userB',
          callerId: 'userA',
          callerName: 'User A',
          receiverId: 'userB',
          receiverName: 'User B',
          callType: 'VIDEO',
          status: 'CALLING',
          timestamp: Date.now()
        });
      });

      const callerDb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(callerDb.collection('calls').doc('call1').update({ status: 'ACCEPTED' }));
      await assertFails(callerDb.collection('calls').doc('call1').update({ status: 'REJECTED' }));
      await assertSucceeds(callerDb.collection('calls').doc('call1').update({ status: 'ENDED' }));
    });

    it('denies transitions from REJECTED or ENDED status', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('calls').doc('call1').set({
          callId: 'call1',
          chatRoomId: 'userA_userB',
          callerId: 'userA',
          callerName: 'User A',
          receiverId: 'userB',
          receiverName: 'User B',
          callType: 'VIDEO',
          status: 'ENDED',
          timestamp: Date.now()
        });
      });

      const receiverDb = testEnv.authenticatedContext('userB').firestore();
      await assertFails(
        receiverDb.collection('calls').doc('call1').update({ status: 'ACCEPTED' })
      );
    });

    it('denies updates to protected call fields (e.g. callerId)', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('calls').doc('call1').set({
          callId: 'call1',
          chatRoomId: 'userA_userB',
          callerId: 'userA',
          callerName: 'User A',
          receiverId: 'userB',
          receiverName: 'User B',
          callType: 'VIDEO',
          status: 'CALLING',
          timestamp: Date.now()
        });
      });

      const receiverDb = testEnv.authenticatedContext('userB').firestore();
      await assertFails(
        receiverDb.collection('calls').doc('call1').update({
          callerId: 'hacker',
          status: 'ACCEPTED'
        })
      );
    });
  });

  describe('Conversation Preferences', () => {
    const preference = {
      conversationId: 'userA_userB',
      pinned: true,
      muted: false,
      archived: false,
      deleted: false,
      updatedAt: Date.now()
    };

    it('allows a user to manage only their own valid conversation preferences', async () => {
      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      const ownPreference = ownerDb.collection('user_chats').doc('userA')
        .collection('preferences').doc('userA_userB');
      await assertSucceeds(ownPreference.set(preference));
      await assertSucceeds(ownPreference.update({ muted: true, updatedAt: Date.now() }));
    });

    it('denies cross-user and malformed conversation preferences', async () => {
      const userBDb = testEnv.authenticatedContext('userB').firestore();
      await assertFails(
        userBDb.collection('user_chats').doc('userA').collection('preferences')
          .doc('userA_userB').set(preference)
      );
      await assertFails(
        userBDb.collection('user_chats').doc('userB').collection('preferences')
          .doc('userA_userB').set({ ...preference, conversationId: 'other' })
      );
    });
  });

  describe('Public Channels', () => {
    const channel = {
      ownerId: 'userA',
      name: 'Updates',
      description: 'Public announcements',
      public: true,
      createdAt: Date.now()
    };

    it('allows the owner to create a validated public channel', async () => {
      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(ownerDb.collection('channels').doc('channel1').set(channel));
    });

    it('allows a user to follow a public channel only with their own user ID', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('channels').doc('channel1').set(channel);
      });

      const viewerDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(
        viewerDb.collection('channels').doc('channel1').collection('subscribers').doc('userB')
          .set({ joinedAt: Date.now() })
      );
      await assertFails(
        viewerDb.collection('channels').doc('channel1').collection('subscribers').doc('userC')
          .set({ joinedAt: Date.now() })
      );
      await assertFails(
        viewerDb.collection('channels').doc('channel1').collection('subscribers').doc('userB')
          .update({ joinedAt: Date.now() })
      );
    });

    it('keeps subscriber IDs private to the subscriber and channel owner', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('channels').doc('channel1').set(channel);
        await context.firestore().collection('channels').doc('channel1')
          .collection('subscribers').doc('userB').set({ joinedAt: Date.now() });
      });

      const subscriberDb = testEnv.authenticatedContext('userB').firestore();
      const otherDb = testEnv.authenticatedContext('userC').firestore();
      await assertSucceeds(
        subscriberDb.collection('channels').doc('channel1').collection('subscribers').doc('userB').get()
      );
      await assertFails(
        otherDb.collection('channels').doc('channel1').collection('subscribers').doc('userB').get()
      );
    });

    it('allows only channel owners to publish updates', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('channels').doc('channel1').set(channel);
      });

      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      const viewerDb = testEnv.authenticatedContext('userB').firestore();
      const post = { authorId: 'userA', text: 'Important update', createdAt: Date.now() };
      await assertSucceeds(
        ownerDb.collection('channels').doc('channel1').collection('posts').doc('post1').set(post)
      );
      await assertFails(
        viewerDb.collection('channels').doc('channel1').collection('posts').doc('post2').set({
          ...post,
          authorId: 'userB'
        })
      );
    });

    it('does not allow clients to tamper with channel subscriber counts', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('channels').doc('channel1').set(channel);
      });

      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(ownerDb.collection('channels').doc('channel1').update({ subscriberCount: 9000 }));
    });
  });

  describe('Stories Collection', () => {
    const story = {
      ownerId: 'userA',
      mediaUrl: 'https://storage.example/story.jpg',
      mediaType: 'IMAGE',
      caption: 'Today',
      createdAt: 1_000,
      expiresAt: 86_401_000,
      audience: 'EVERYONE'
    };

    it('allows an owner to publish an image story with a maximum 24-hour lifetime', async () => {
      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(ownerDb.collection('stories').doc('story1').set(story));
    });

    it('denies stories that exceed the 24-hour lifetime', async () => {
      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        ownerDb.collection('stories').doc('story1').set({
          ...story,
          expiresAt: story.expiresAt + 1
        })
      );
    });

    it('denies owners from changing immutable story identity fields', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('stories').doc('story1').set(story);
      });

      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(ownerDb.collection('stories').doc('story1').update({ ownerId: 'userB' }));
    });

    it('allows users to create or update only their own story view record', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('stories').doc('story1').set(story);
      });

      const ownerDb = testEnv.authenticatedContext('userA').firestore();
      const viewerDb = testEnv.authenticatedContext('userB').firestore();
      const ownerView = ownerDb.collection('stories').doc('story1').collection('views').doc('userA');
      const viewerView = viewerDb.collection('stories').doc('story1').collection('views').doc('userB');
      const otherView = viewerDb.collection('stories').doc('story1').collection('views').doc('userA');

      await assertSucceeds(viewerView.set({ viewedAt: Date.now() }));
      await assertSucceeds(viewerView.set({ viewedAt: Date.now() }));
      await assertFails(ownerView.set({ viewedAt: Date.now() }));
      await assertFails(otherView.set({ viewedAt: Date.now() }));
    });
  });

  describe('Global Public Room - Unauthenticated Access', () => {
    it('denies unauthenticated users from reading or writing messages in global_public_room', async () => {
      const db = testEnv.unauthenticatedContext().firestore();
      await assertFails(db.collection('chat_rooms').doc('global_public_room').collection('messages').doc('msg1').get());
      await assertFails(db.collection('chat_rooms').doc('global_public_room').collection('messages').doc('msg1').set({
        senderId: 'hacker',
        text: 'unauth'
      }));
    });

    it('allows authenticated users to read and write in global_public_room', async () => {
      const db = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(db.collection('chat_rooms').doc('global_public_room').get());
    });
  });

  describe('Message Reactions - Comprehensive Security Tests', () => {
    const room = 'userA_userB';

    it('allows user to add, change, and remove their own allowed reaction', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgReaction').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: {}
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      // Add reaction
      await assertSucceeds(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgReaction').update({
          reactions: { 'userA': '❤️' }
        })
      );
      // Change reaction
      await assertSucceeds(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgReaction').update({
          reactions: { 'userA': '😂' }
        })
      );
      // Remove reaction
      await assertSucceeds(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgReaction').update({
          reactions: {}
        })
      );
    });

    it('denies non-participant (userC) from adding a reaction', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgUnauth').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: {}
        });
      });

      const userCDb = testEnv.authenticatedContext('userC').firestore();
      await assertFails(
        userCDb.collection('chat_rooms').doc(room).collection('messages').doc('msgUnauth').update({
          reactions: { 'userC': '❤️' }
        })
      );
    });

    it('rejects unsupported emojis and non-string values', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgReaction2').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: {}
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      // Unsupported emoji
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgReaction2').update({
          reactions: { 'userA': '🔥' }
        })
      );
      // Non-string value
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgReaction2').update({
          reactions: { 'userA': 123 }
        })
      );
    });

    it('rejects changes to another users reaction or multiple user keys', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgReaction3').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: { 'userB': '👍' }
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      // Try to change userB's reaction
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgReaction3').update({
          reactions: { 'userB': '❤️' }
        })
      );
      // Try to modify own reaction AND another user's reaction simultaneously
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgReaction3').update({
          reactions: { 'userA': '❤️', 'userB': '❤️' }
        })
      );
    });

    it('rejects reactions on deleted messages', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgDeleted').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'ይህ መልእክት ተሰርዟል',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: true,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: {}
        });
      });

      const userBDb = testEnv.authenticatedContext('userB').firestore();
      await assertFails(
        userBDb.collection('chat_rooms').doc(room).collection('messages').doc('msgDeleted').update({
          reactions: { 'userB': '👍' }
        })
      );
    });

    it('allows legacy messages without a reactions field', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgLegacy').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Legacy message',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null
        });
      });

      const userBDb = testEnv.authenticatedContext('userB').firestore();
      await assertSucceeds(
        userBDb.collection('chat_rooms').doc(room).collection('messages').doc('msgLegacy').update({
          reactions: { 'userB': '❤️' }
        })
      );
    });

    it('rejects reaction updates combined with text modification', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgMix1').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: {}
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgMix1').update({
          reactions: { 'userA': '❤️' },
          text: 'Tampered text'
        })
      );
    });

    it('rejects reaction updates combined with isRead modification', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgMix2').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: {}
        });
      });

      const userBDb = testEnv.authenticatedContext('userB').firestore();
      await assertFails(
        userBDb.collection('chat_rooms').doc(room).collection('messages').doc('msgMix2').update({
          reactions: { 'userB': '❤️' },
          isRead: true
        })
      );
    });

    it('rejects reaction updates combined with isEdited modification', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgMix3').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: {}
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgMix3').update({
          reactions: { 'userA': '❤️' },
          isEdited: true
        })
      );
    });

    it('rejects reaction updates combined with isDeleted modification', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgMix4').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: {}
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgMix4').update({
          reactions: { 'userA': '❤️' },
          isDeleted: true
        })
      );
    });

    it('preserves other users reactions when updating own reaction via field path', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgPreserve').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: { 'userA': '❤️', 'userB': '👍' }
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertSucceeds(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgPreserve').update({
          'reactions.userA': '😂'
        })
      );

      const doc = await testEnv.authenticatedContext('userA').firestore()
        .collection('chat_rooms').doc(room).collection('messages').doc('msgPreserve').get();
      const data = doc.data()!;
      const reactions = data.reactions as Record<string, string>;
      expect(reactions.userA).toBe('😂');
      expect(reactions.userB).toBe('👍');
    });

    it('denies userA from removing userB reaction while changing own reaction in full-map update', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('chat_rooms').doc(room).collection('messages').doc('msgRemoveOther').set({
          senderId: 'userA',
          senderName: 'User A',
          senderAvatarUrl: null,
          text: 'Hello',
          mediaUrl: null,
          messageType: 'TEXT',
          timestamp: Date.now(),
          isRead: false,
          isEdited: false,
          isDeleted: false,
          replyToMessageId: null,
          replyToSenderName: null,
          replyToText: null,
          reactions: { 'userA': '❤️', 'userB': '👍' }
        });
      });

      const userADb = testEnv.authenticatedContext('userA').firestore();
      await assertFails(
        userADb.collection('chat_rooms').doc(room).collection('messages').doc('msgRemoveOther').update({
          reactions: { 'userA': '😂' }
        })
      );
    });
  });

});
