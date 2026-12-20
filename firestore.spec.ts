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

    it('denies group admin from changing adminId, memberIds, or createdAt', async () => {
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
      await assertFails(adminDb.collection('groups').doc('group1').update({ memberIds: ['userA'] }));
      await assertFails(adminDb.collection('groups').doc('group1').update({ createdAt: 123456789 }));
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
